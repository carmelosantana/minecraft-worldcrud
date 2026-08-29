package org.xpfarm.worldcrud;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages player data for sticky logout functionality.
 *
 * <p>Persists a full {@link LogoutLocation} per UUID (world + exact position) to
 * {@code playerdata.yml} under {@code last-locations.<uuid>}, writing through on every
 * update so a crash never loses the most recent logout position (bug #13). A best-effort
 * read of the legacy {@code last-worlds.<uuid>} world-only schema is kept for one upgrade.
 */
public class PlayerDataManager {

    private static final String LOCATIONS_KEY = "last-locations";
    private static final String LEGACY_WORLDS_KEY = "last-worlds";
    /** Below this per-axis delta a stored location is treated as "where vanilla put them". */
    private static final double RESTORE_EPSILON = 0.5;

    private final WorldCRUDPlugin plugin;
    private final File playerDataFile;
    private FileConfiguration playerDataConfig;
    private final Map<UUID, LogoutLocation> lastLocationCache;

    public PlayerDataManager(WorldCRUDPlugin plugin) {
        this.plugin = plugin;
        this.playerDataFile = new File(plugin.getDataFolder(), "playerdata.yml");
        this.lastLocationCache = new ConcurrentHashMap<>();
        loadPlayerData();
    }

    /**
     * Load player data from file, reading the current {@code last-locations} schema plus a
     * best-effort pass over any legacy {@code last-worlds} world-only entries.
     */
    private void loadPlayerData() {
        if (!playerDataFile.exists()) {
            plugin.getDataFolder().mkdirs();
            try {
                playerDataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Could not create playerdata.yml: " + e.getMessage());
                // Keep an in-memory config so write-through/save never NPEs (bug #15).
                playerDataConfig = new YamlConfiguration();
                return;
            }
        }

        playerDataConfig = YamlConfiguration.loadConfiguration(playerDataFile);

        // Current schema: full locations.
        ConfigurationSection locations = playerDataConfig.getConfigurationSection(LOCATIONS_KEY);
        if (locations != null) {
            for (String uuidString : locations.getKeys(false)) {
                try {
                    UUID playerUuid = UUID.fromString(uuidString);
                    ConfigurationSection record = locations.getConfigurationSection(uuidString);
                    LogoutLocation loc = record != null
                            ? LogoutLocation.fromMap(record.getValues(false))
                            : null;
                    if (loc != null) {
                        lastLocationCache.put(playerUuid, loc);
                    }
                } catch (IllegalArgumentException e) {
                    plugin.logDebug("Invalid UUID in playerdata.yml: " + uuidString);
                }
            }
        }

        // Best-effort: read legacy world-only entries as coordinate-less locations. Any UUID
        // already present under the new schema wins.
        ConfigurationSection legacy = playerDataConfig.getConfigurationSection(LEGACY_WORLDS_KEY);
        if (legacy != null) {
            for (String uuidString : legacy.getKeys(false)) {
                try {
                    UUID playerUuid = UUID.fromString(uuidString);
                    if (lastLocationCache.containsKey(playerUuid)) {
                        continue;
                    }
                    String worldName = legacy.getString(uuidString);
                    if (worldName != null && !worldName.isEmpty()) {
                        lastLocationCache.put(playerUuid, LogoutLocation.worldOnly(worldName));
                    }
                } catch (IllegalArgumentException e) {
                    plugin.logDebug("Invalid UUID in playerdata.yml (legacy): " + uuidString);
                }
            }
        }

        plugin.logDebug("Loaded player data for " + lastLocationCache.size() + " players");
    }

    /**
     * Save player data to file. Guards against a null config (file creation failed at
     * load, bug #15) by recreating an in-memory {@link YamlConfiguration} so a shutdown
     * save never NPEs; that save is still attempted so the data survives if the folder
     * recovered.
     */
    public void savePlayerData() {
        if (playerDataConfig == null) {
            playerDataConfig = new YamlConfiguration();
        }
        try {
            // Rewrite the store: clear both the current and legacy sections.
            playerDataConfig.set(LOCATIONS_KEY, null);
            playerDataConfig.set(LEGACY_WORLDS_KEY, null);

            for (Map.Entry<UUID, LogoutLocation> entry : lastLocationCache.entrySet()) {
                playerDataConfig.set(LOCATIONS_KEY + "." + entry.getKey(), entry.getValue().toMap());
            }

            playerDataConfig.save(playerDataFile);
            plugin.logDebug("Saved player data for " + lastLocationCache.size() + " players");
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save playerdata.yml: " + e.getMessage());
        }
    }

    /**
     * Record a player's exact current location as their last location and flush
     * immediately (write-through, bug #13).
     */
    public void setLastLocation(Player player) {
        if (player == null) return;
        setLastLocation(player, player.getLocation());
    }

    /**
     * Record an explicit location as a player's last location and flush immediately.
     */
    public void setLastLocation(Player player, Location location) {
        if (player == null || location == null || location.getWorld() == null) return;

        LogoutLocation loc = new LogoutLocation(
                location.getWorld().getName(),
                location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch());
        lastLocationCache.put(player.getUniqueId(), loc);
        savePlayerData();
        plugin.logDebug("Set last location for " + player.getName() + ": "
                + loc.getWorld() + " (" + loc.getX() + ", " + loc.getY() + ", " + loc.getZ() + ")");
    }

    /**
     * Get a player's stored last location, or null if none.
     */
    public LogoutLocation getLastLocation(Player player) {
        if (player == null) return null;
        return lastLocationCache.get(player.getUniqueId());
    }

    /**
     * Get a stored last location by UUID, or null if none.
     */
    public LogoutLocation getLastLocation(UUID playerUuid) {
        return lastLocationCache.get(playerUuid);
    }

    /**
     * A read-only snapshot of every stored last location, for enumeration by the
     * {@code playerdata list} command.
     */
    public Map<UUID, LogoutLocation> getAllLastLocations() {
        return Collections.unmodifiableMap(new HashMap<>(lastLocationCache));
    }

    /**
     * Check if sticky logout is enabled for a specific world
     */
    public boolean isStickyLogoutEnabled(String worldName) {
        if (worldName == null) return false;

        FileConfiguration config = plugin.getConfig();

        // Check global setting first
        boolean globalEnabled = config.getBoolean("sticky-logout.enabled", true);
        if (!globalEnabled) return false;

        // Check world-specific setting
        String worldPath = "sticky-logout.worlds." + worldName + ".enabled";
        if (config.contains(worldPath)) {
            return config.getBoolean(worldPath, true);
        }

        // Default to enabled if not specified
        return true;
    }

    /**
     * Check if sticky logout is enabled globally
     */
    public boolean isStickyLogoutEnabled() {
        return plugin.getConfig().getBoolean("sticky-logout.enabled", true);
    }

    /**
     * Restore a player to their stored last location on join, if sticky logout is enabled
     * (globally and for the stored world) and a location is stored.
     *
     * <p>Fixes the old join-time restore (issue #03 §1), which bailed whenever the player
     * was already in the recorded world -- almost always true -- and only ever teleported
     * to world spawn. This teleports to the exact stored coordinates, but only when they
     * differ meaningfully from where vanilla placed the player (a different world, or a
     * per-axis delta above {@link #RESTORE_EPSILON}), so it does not fight vanilla for a
     * player who logged out and back in at the same spot. A world-only legacy entry
     * restores to the world's spawn.
     *
     * <p>If the stored world no longer exists the entry is evicted and restore is skipped.
     *
     * @return true if the player was actually teleported (and greeted)
     */
    public boolean restoreLastLocation(Player player) {
        if (player == null) return false;

        if (!isStickyLogoutEnabled()) {
            plugin.logDebug("Sticky logout is globally disabled");
            return false;
        }

        LogoutLocation stored = getLastLocation(player);
        if (stored == null) {
            plugin.logDebug("No last location recorded for " + player.getName());
            return false;
        }

        if (!isStickyLogoutEnabled(stored.getWorld())) {
            plugin.logDebug("Sticky logout disabled for world: " + stored.getWorld());
            return false;
        }

        World world = Bukkit.getWorld(stored.getWorld());
        if (world == null) {
            plugin.logDebug("Last world no longer exists: " + stored.getWorld() + " (evicting entry)");
            lastLocationCache.remove(player.getUniqueId());
            savePlayerData();
            return false;
        }

        Location target = stored.hasCoords()
                ? new Location(world, stored.getX(), stored.getY(), stored.getZ(), stored.getYaw(), stored.getPitch())
                : world.getSpawnLocation();

        Location current = player.getLocation();
        if (!needsTeleport(current, target)) {
            plugin.logDebug("Player " + player.getName() + " already at stored location in " + stored.getWorld());
            return false;
        }

        if (player.teleport(target)) {
            plugin.sendMessage(player, "Welcome back! Returned to your last location in: " + stored.getWorld(),
                    net.kyori.adventure.text.format.NamedTextColor.GREEN);
            plugin.logDebug("Restored " + player.getName() + " to last location in " + stored.getWorld());
            return true;
        }
        plugin.getLogger().warning("Failed to restore " + player.getName() + " to last location in "
                + stored.getWorld());
        return false;
    }

    /**
     * True when {@code target} differs from {@code current} enough to warrant a teleport:
     * a different world, or a per-axis coordinate delta above {@link #RESTORE_EPSILON}.
     */
    private boolean needsTeleport(Location current, Location target) {
        if (current == null || current.getWorld() == null || target.getWorld() == null) {
            return true;
        }
        if (!current.getWorld().equals(target.getWorld())) {
            return true;
        }
        return Math.abs(current.getX() - target.getX()) > RESTORE_EPSILON
                || Math.abs(current.getY() - target.getY()) > RESTORE_EPSILON
                || Math.abs(current.getZ() - target.getZ()) > RESTORE_EPSILON;
    }

    /**
     * Rewrite every stored location whose world name is {@code oldName} so it points at
     * {@code newName}, preserving coordinates, then persist. Called when a world is renamed
     * so sticky-logout does not strand players on a name that no longer exists (bug #14).
     *
     * @return number of references rewritten
     */
    public int renameWorldReferences(String oldName, String newName) {
        int changed = LogoutLocation.renameReferences(lastLocationCache, oldName, newName);
        if (changed > 0) {
            savePlayerData();
            plugin.logDebug("Migrated " + changed + " sticky location reference(s) from "
                    + oldName + " to " + newName);
        }
        return changed;
    }

    /**
     * Remove a player's data (for cleanup) and flush.
     */
    public void removePlayerData(UUID playerUuid) {
        if (lastLocationCache.remove(playerUuid) != null) {
            savePlayerData();
        }
    }

    /**
     * Get the number of tracked players
     */
    public int getTrackedPlayerCount() {
        return lastLocationCache.size();
    }

    /**
     * Clear all player data
     */
    public void clearAllData() {
        lastLocationCache.clear();
        savePlayerData();
    }
}
