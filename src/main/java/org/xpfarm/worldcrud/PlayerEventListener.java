package org.xpfarm.worldcrud;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Handles player events for sticky logout functionality
 */
public class PlayerEventListener implements Listener {
    
    private final WorldCRUDPlugin plugin;
    private final PlayerDataManager playerDataManager;
    
    public PlayerEventListener(WorldCRUDPlugin plugin, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
    }
    
    /**
     * Handle player join events for sticky logout
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        
        if (!playerDataManager.isStickyLogoutEnabled()) {
            plugin.logDebug("Sticky logout disabled, skipping teleport for " + player.getName());
            return;
        }
        
        // Delay teleportation slightly to ensure player is fully loaded
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    boolean teleported = playerDataManager.restoreLastLocation(player);

                    if (teleported) {
                        plugin.logDebug("Successfully restored " + player.getName() + " to last location on join");
                    } else {
                        plugin.logDebug("No restore needed for " + player.getName() + " on join");
                        // Record current full location if none stored yet.
                        if (playerDataManager.getLastLocation(player) == null) {
                            playerDataManager.setLastLocation(player);
                            plugin.logDebug("Recorded initial location for " + player.getName() + ": " + player.getWorld().getName());
                        }
                    }
                } catch (Exception e) {
                    plugin.getLogger().warning("Error handling sticky logout for " + player.getName() + ": " + e.getMessage());
                }
            }
        }.runTaskLater(plugin, 20L); // Delay by 1 second (20 ticks)
    }
    
    /**
     * Handle player quit events to record their last world
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        
        if (!playerDataManager.isStickyLogoutEnabled()) {
            return;
        }
        
        try {
            // Record the exact location they're leaving as their last location.
            String currentWorldName = player.getWorld().getName();

            if (playerDataManager.isStickyLogoutEnabled(currentWorldName)) {
                playerDataManager.setLastLocation(player);
                plugin.logDebug("Recorded logout location for " + player.getName() + ": " + currentWorldName);
            } else {
                plugin.logDebug("Sticky logout disabled for world " + currentWorldName + ", not recording for " + player.getName());
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Error recording last location for " + player.getName() + ": " + e.getMessage());
        }
    }
    
    /**
     * Handle world change events to track player movement
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        
        if (!playerDataManager.isStickyLogoutEnabled()) {
            return;
        }
        
        try {
            // Record the exact location in the new world as their current location.
            String newWorldName = player.getWorld().getName();

            if (playerDataManager.isStickyLogoutEnabled(newWorldName)) {
                playerDataManager.setLastLocation(player);
                plugin.logDebug("Updated last location for " + player.getName() + " to: " + newWorldName);
            } else {
                plugin.logDebug("Sticky logout disabled for world " + newWorldName + ", not updating for " + player.getName());
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Error updating last location for " + player.getName() + ": " + e.getMessage());
        }
    }
}
