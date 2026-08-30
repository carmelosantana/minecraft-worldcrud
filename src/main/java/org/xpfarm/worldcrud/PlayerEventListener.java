package org.xpfarm.worldcrud;

import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

/**
 * Handles player events for sticky-logout <em>and</em> the creative world's gamemode + inventory
 * swap.
 *
 * <p>On the world-change path (the same {@link PlayerChangedWorldEvent} sticky-logout already
 * touched), entering the creative world forces CREATIVE and swaps to a separate creative inventory;
 * leaving restores the player's prior gamemode and their survival inventory. Join and quit are
 * handled too: a player who spawns into creative is switched in, and a player who quits while in
 * creative has their survival inventory and prior gamemode restored into the live player object
 * before Minecraft persists it — so creative-spawned items can never leak into survival.
 */
public class PlayerEventListener implements Listener {

    private final WorldCRUDPlugin plugin;
    private final PlayerDataManager playerDataManager;
    private final CreativeWorldService creativeWorldService;
    private final WorldInventoryService inventoryService;

    public PlayerEventListener(WorldCRUDPlugin plugin, PlayerDataManager playerDataManager,
                              CreativeWorldService creativeWorldService,
                              WorldInventoryService inventoryService) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        this.creativeWorldService = creativeWorldService;
        this.inventoryService = inventoryService;
    }
    
    /**
     * Handle player join events for sticky logout
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Creative swap runs regardless of sticky-logout. The persisted active profile — not the
        // world alone — decides what the live inventory represents, so a reload/crash that lands a
        // player back in creative with creative items live never captures those as survival.
        try {
            UUID id = player.getUniqueId();
            boolean inCreative = creativeWorldService.isCreativeWorld(player.getWorld().getName());
            switch (WorldInventoryService.reconcileJoin(inCreative, inventoryService.currentProfile(id))) {
                case ENTER_CREATIVE -> enterCreative(player);
                case KEEP_CREATIVE -> player.setGameMode(creativeWorldService.creativeGameMode());
                case RESTORE_SURVIVAL -> restoreSurvival(player);
                case KEEP_SURVIVAL ->
                        inventoryService.setCurrentProfile(id, WorldInventoryService.PROFILE_SURVIVAL);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Error applying creative state for " + player.getName()
                    + " on join: " + e.getMessage());
        }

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
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();

        // If they quit while in creative, restore the survival inventory and prior gamemode into the
        // live player so Minecraft persists survival — creative items are stored, never saved as
        // theirs. Runs before the sticky-logout MONITOR block so the recorded location is unaffected.
        try {
            if (WorldInventoryService.PROFILE_CREATIVE.equals(inventoryService.currentProfile(id))) {
                inventoryService.capture(player, WorldInventoryService.PROFILE_CREATIVE);
                inventoryService.apply(player, WorldInventoryService.PROFILE_SURVIVAL);
                player.setGameMode(inventoryService.takePriorGameMode(id).orElse(GameMode.SURVIVAL));
                // The live inventory is now survival, and Minecraft is about to persist it — record
                // that write-through so the next join does not treat this as a fresh creative entry.
                inventoryService.setCurrentProfile(id, WorldInventoryService.PROFILE_SURVIVAL);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Error restoring survival state for " + player.getName()
                    + " on quit: " + e.getMessage());
        }
    }

    /** Record the player's last location on quit for sticky-logout (unless the world opts out). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuitSticky(PlayerQuitEvent event) {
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

        // Creative gamemode + inventory swap runs regardless of sticky-logout.
        try {
            World from = event.getFrom();
            World to = player.getWorld();
            boolean wasCreative = from != null && creativeWorldService.isCreativeWorld(from.getName());
            boolean nowCreative = to != null && creativeWorldService.isCreativeWorld(to.getName());
            if (nowCreative && !wasCreative) {
                enterCreative(player);
            } else if (wasCreative && !nowCreative) {
                leaveCreative(player);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Error applying creative swap for " + player.getName()
                    + " on world change: " + e.getMessage());
        }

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

    /**
     * Switch a player into the creative world: remember their current gamemode, swap their live
     * (survival) inventory out for the creative one, and force CREATIVE.
     */
    private void enterCreative(Player player) {
        UUID id = player.getUniqueId();
        inventoryService.setPriorGameMode(id, player.getGameMode());
        inventoryService.swapProfiles(player,
                WorldInventoryService.PROFILE_SURVIVAL, WorldInventoryService.PROFILE_CREATIVE);
        player.setGameMode(creativeWorldService.creativeGameMode());
        plugin.logDebug("Entered creative world: " + player.getName());
    }

    /**
     * Switch a player out of the creative world: store the creative inventory, restore the survival
     * one, and restore the gamemode they had before entering (defaulting to SURVIVAL).
     */
    private void leaveCreative(Player player) {
        UUID id = player.getUniqueId();
        inventoryService.swapProfiles(player,
                WorldInventoryService.PROFILE_CREATIVE, WorldInventoryService.PROFILE_SURVIVAL);
        player.setGameMode(inventoryService.takePriorGameMode(id).orElse(GameMode.SURVIVAL));
        plugin.logDebug("Left creative world: " + player.getName());
    }

    /**
     * Reconcile a player who is marked as being in creative but spawned outside the creative world
     * (a crash/edge). Their live inventory is untrusted creative content, so restore the stored
     * survival profile and prior gamemode <em>without</em> capturing — never overwrite the good
     * survival profile with creative items. Then persist the survival marker.
     */
    private void restoreSurvival(Player player) {
        UUID id = player.getUniqueId();
        inventoryService.apply(player, WorldInventoryService.PROFILE_SURVIVAL);
        player.setGameMode(inventoryService.takePriorGameMode(id).orElse(GameMode.SURVIVAL));
        inventoryService.setCurrentProfile(id, WorldInventoryService.PROFILE_SURVIVAL);
        plugin.logDebug("Reconciled stale creative state to survival: " + player.getName());
    }
}
