package org.xpfarm.worldcrud;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.xpfarm.worldcrud.generators.ClassicSkyblockGenerator;
import net.kyori.adventure.text.format.NamedTextColor;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;

public class WorldManager {

    /** Generator id persisted for classic-skyblock worlds; matches {@link WorldRegistry}. */
    private static final String SKYBLOCK_GENERATOR = "SKYBLOCK_CLASSIC";

    /**
     * A synchronous world op (unload/precheck) that runs longer than this on the main thread
     * logs a coarse stall WARNING. The heavy folder I/O runs off-thread; this only catches the
     * remaining main-thread work.
     */
    private static final long MAIN_THREAD_STALL_WARN_MS = 1000L;

    private final WorldCRUDPlugin plugin;
    private final Logger logger;
    private final Set<String> managedWorlds;
    private final Map<String, WorldTypes> worldTypeMap;
    private final WorldRegistry registry;

    public WorldManager(WorldCRUDPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.managedWorlds = new HashSet<>();
        this.worldTypeMap = new HashMap<>();
        // The persistent registry is the source of truth for world knowledge. It is populated
        // by the startup sequence (load/adopt/auto-load) in WorldCRUDPlugin.onEnable, so we do
        // NOT eagerly scan Bukkit.getWorlds() and blindly map everything to NORMAL here.
        this.registry = new WorldRegistry(plugin);
    }

    /** The persistent world registry backing this manager. */
    public WorldRegistry getRegistry() {
        return registry;
    }

    /**
     * Convert a border radius (blocks) to the diameter Bukkit's {@code WorldBorder#setSize}
     * expects. Widening to {@code double} BEFORE the multiply avoids the int overflow the old
     * {@code radius * 2} expression suffered for large radii (e.g. 1_100_000_000 wrapped
     * negative). Pure and unit-tested.
     */
    static double borderDiameter(int radius) {
        return (double) radius * 2.0;
    }

    /**
     * Whether {@code name} is one of the supplied core-world names. Null-safe. Pure helper that
     * lets the core guard be unit-tested without a running server (the live guard resolves the
     * core set through {@link WorldRegistry#isCore(String)}).
     */
    static boolean isCoreWorldName(String name, Set<String> coreWorldNames) {
        return name != null && coreWorldNames.contains(name);
    }

    public boolean createWorld(String worldName, WorldTypes worldType) {
        return createWorld(worldName, worldType, -1);
    }
    
    public boolean createWorld(String worldName, WorldTypes worldType, int borderSize) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        
        // Check if world already exists (loaded)
        if (Bukkit.getWorld(worldName) != null) {
            plugin.logDebug("World " + worldName + " already exists");
            return false;
        }

        // Bug #11: refuse if a world FOLDER already exists on disk even though it is not loaded.
        // Otherwise WorldCreator would silently ADOPT the pre-existing folder under whatever
        // type/generator we asked for, corrupting its real identity. The caller must `load` it.
        if (worldFolderExistsOnDisk(worldName)) {
            plugin.logDebug("World folder for " + worldName
                    + " already exists on disk; refusing to create (use `load` instead)");
            return false;
        }

        try {
            WorldCreator creator = new WorldCreator(worldName);
            String generatorId = null;
            World.Environment environment = World.Environment.NORMAL;

            // Set world type based on enum
            switch (worldType) {
                case NORMAL:
                    creator.environment(World.Environment.NORMAL);
                    break;
                case SKYBLOCK_CLASSIC:
                    creator.environment(World.Environment.NORMAL);
                    creator.generator(new ClassicSkyblockGenerator());
                    creator.generateStructures(false);
                    generatorId = SKYBLOCK_GENERATOR;
                    plugin.logDebug("Creating Classic Skyblock world with custom generator");
                    break;
            }

            World world = creator.createWorld();
            if (world != null) {
                // For skyblock worlds, we need to populate the spawn chunk with chests and other features
                if (worldType == WorldTypes.SKYBLOCK_CLASSIC) {
                    // Schedule population for next tick to ensure chunk is fully generated
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        populateSkyblockWorld(world, worldType);
                    });
                }

                // Set world border if size is specified
                if (borderSize > 0) {
                    WorldBorder border = world.getWorldBorder();
                    border.setCenter(world.getSpawnLocation());
                    // Widen BEFORE multiply so a large radius cannot overflow int (bug fix).
                    border.setSize(borderDiameter(borderSize));
                    plugin.logDebug("Set world border for " + worldName + " to " + borderSize + " blocks radius");
                }

                managedWorlds.add(worldName);
                worldTypeMap.put(worldName, worldType);

                // Persist the real identity in the registry so it survives restarts and drives
                // `info`, auto-load and reload (bug: create never recorded to the registry).
                registry.register(new WorldEntry(
                        worldName, worldType, environment, generatorId,
                        borderSize > 0 ? borderSize : -1, null, null, true));

                plugin.logDebug("Created world: " + worldName + " of type: " + worldType +
                    (borderSize > 0 ? " with border size: " + borderSize : ""));
                return true;
            }
        } catch (Exception e) {
            logger.severe("Failed to create world " + worldName + ": " + e.getMessage());
        }

        return false;
    }

    /**
     * Whether a real world folder already exists on disk for {@code name} — either a directory
     * that contains {@code level.dat} (a fully generated world), or simply a directory of that
     * name in the world container. Used by {@code createWorld} so a create cannot silently adopt
     * a pre-existing folder under the wrong type/generator.
     */
    private boolean worldFolderExistsOnDisk(String name) {
        File folder = new File(Bukkit.getWorldContainer(), name);
        return folder.isDirectory();
    }
    
    public boolean deleteWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);

        if (world == null) {
            plugin.logDebug("World " + worldName + " does not exist");
            return false;
        }

        // Core guard (bug #1 guardrail): never delete a server core world.
        if (registry.isCore(worldName)) {
            plugin.logDebug("Refusing to delete core world: " + worldName);
            return false;
        }

        final String name = worldName;

        // --- Synchronous, main-thread section: teleport out + unload. Timed for a stall warning.
        long start = System.currentTimeMillis();

        // Teleport all players out of the world
        Location spawnLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        for (Player player : world.getPlayers()) {
            player.teleport(spawnLocation);
            plugin.sendMessage(player, "You have been teleported out of " + name + " as it's being deleted", NamedTextColor.YELLOW);
        }

        // Unload the world (save=false; we are deleting it). Capture the folder before unload.
        File worldFolder = world.getWorldFolder();
        boolean unloaded = Bukkit.unloadWorld(world, false);

        long elapsed = System.currentTimeMillis() - start;
        if (elapsed > MAIN_THREAD_STALL_WARN_MS) {
            logger.warning("deleteWorld unload/precheck for '" + name + "' blocked the main thread for "
                    + elapsed + " ms (threshold " + MAIN_THREAD_STALL_WARN_MS + " ms)");
        }

        if (!unloaded) {
            plugin.logDebug("Failed to unload world " + name + " for deletion");
            return false;
        }

        // --- Async section: recursive folder delete OFF the main thread. Registry/state are only
        // mutated after a FULLY verified delete (hopped back to the main thread for Bukkit-affinity).
        Path worldPath = worldFolder.toPath();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean deleted = deleteWorldFolder(worldPath);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (deleted) {
                    managedWorlds.remove(name);
                    worldTypeMap.remove(name);
                    registry.remove(name);
                    plugin.logDebug("Deleted world: " + name);
                } else {
                    // Folder I/O failed: leave the world consistently registered (not half-gone).
                    logger.severe("Failed to delete world folder for '" + name
                            + "'; it remains registered so state stays consistent. "
                            + "Re-run delete or reload to recover.");
                }
            });
        });

        // Contract: the world is unloaded and its removal is initiated; report success now. Folder
        // I/O and registry removal complete asynchronously and log on failure (see report).
        return true;
    }
    
    public boolean renameWorld(String oldName, String newName) {
        if (oldName == null || newName == null || oldName.trim().isEmpty() || newName.trim().isEmpty()) {
            return false;
        }
        
        oldName = oldName.trim();
        newName = newName.trim();

        World world = Bukkit.getWorld(oldName);
        if (world == null) {
            return false;
        }

        // Core guard: never rename a server core world.
        if (registry.isCore(oldName)) {
            plugin.logDebug("Refusing to rename core world: " + oldName);
            return false;
        }

        // Check if new name already exists (loaded or on disk).
        if (Bukkit.getWorld(newName) != null || worldFolderExistsOnDisk(newName)) {
            plugin.logDebug("Cannot rename to " + newName + ": name already in use");
            return false;
        }

        // Snapshot the registry entry so we can reattach the generator on reload and carry the
        // world's identity forward.
        WorldEntry entry = registry.get(oldName);

        // Teleport players out
        Location spawnLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        for (Player player : world.getPlayers()) {
            player.teleport(spawnLocation);
        }

        File oldFolder = world.getWorldFolder();
        File newFolder = new File(oldFolder.getParent(), newName);
        World.Environment environment = world.getEnvironment();

        // Unload (save=true) so the folder is quiescent before the move.
        long start = System.currentTimeMillis();
        boolean unloaded = Bukkit.unloadWorld(world, true);
        long elapsed = System.currentTimeMillis() - start;
        if (elapsed > MAIN_THREAD_STALL_WARN_MS) {
            logger.warning("renameWorld unload for '" + oldName + "' blocked the main thread for "
                    + elapsed + " ms (threshold " + MAIN_THREAD_STALL_WARN_MS + " ms)");
        }
        if (!unloaded) {
            plugin.logDebug("Failed to unload world " + oldName + " for rename");
            return false;
        }

        // Move the folder: prefer an atomic move, fall back to copy-then-delete across filesystems.
        boolean moved = moveWorldFolder(oldFolder.toPath(), newFolder.toPath());
        if (!moved) {
            logger.severe("Failed to move world folder from " + oldName + " to " + newName
                    + "; reloading original world so it does not vanish.");
            reloadWorld(oldName, environment, entry != null ? entry.getGenerator() : null);
            return false;
        }

        // Reload under the new name so the world is actually online again, reattaching the
        // generator from the registry entry.
        World reloaded = reloadWorld(newName, environment, entry != null ? entry.getGenerator() : null);
        if (reloaded == null) {
            // Move succeeded but reload failed: move back and re-load the original so nothing is lost.
            logger.severe("Renamed folder but failed to load '" + newName
                    + "'; attempting to restore original world '" + oldName + "'.");
            if (moveWorldFolder(newFolder.toPath(), oldFolder.toPath())) {
                reloadWorld(oldName, environment, entry != null ? entry.getGenerator() : null);
            } else {
                logger.severe("Could not restore world folder to '" + oldName
                        + "'; manual intervention may be required.");
            }
            return false;
        }

        // Success: migrate registry, in-memory maps and sticky player references.
        registry.rename(oldName, newName);
        managedWorlds.remove(oldName);
        managedWorlds.add(newName);
        WorldTypes worldType = worldTypeMap.remove(oldName);
        if (worldType != null) {
            worldTypeMap.put(newName, worldType);
        }
        plugin.getPlayerDataManager().renameWorldReferences(oldName, newName);

        plugin.logDebug("Renamed world from " + oldName + " to " + newName);
        return true;
    }

    /**
     * Move a world folder, preferring an atomic move and falling back to a recursive
     * copy-then-delete when the source and destination are on different filesystems (or the OS
     * cannot move atomically). Returns {@code true} only on a fully completed move.
     */
    private boolean moveWorldFolder(Path source, Path target) {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (AtomicMoveNotSupportedException e) {
            return copyThenDelete(source, target);
        } catch (IOException e) {
            // Cross-filesystem or other move failure: try the copy-then-delete fallback once.
            plugin.logDebug("Atomic move failed (" + e.getMessage() + "); trying copy-then-delete");
            return copyThenDelete(source, target);
        }
    }

    private boolean copyThenDelete(Path source, Path target) {
        try {
            Files.walkFileTree(source, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    Files.createDirectories(target.resolve(source.relativize(dir)));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.copy(file, target.resolve(source.relativize(file)),
                            StandardCopyOption.COPY_ATTRIBUTES);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to copy world folder from " + source + " to " + target, e);
            return false;
        }
        // Only remove the source after a fully successful copy.
        if (!deleteWorldFolder(source)) {
            logger.severe("Copied world folder to " + target + " but failed to remove the old folder "
                    + source + "; both copies now exist.");
            return false;
        }
        return true;
    }

    /**
     * (Re)load a world by name, reattaching the classic-skyblock generator when the stored
     * generator id calls for it. Returns the loaded {@link World} or {@code null} on failure.
     */
    private World reloadWorld(String name, World.Environment environment, String generatorId) {
        try {
            WorldCreator creator = new WorldCreator(name);
            creator.environment(environment != null ? environment : World.Environment.NORMAL);
            if (SKYBLOCK_GENERATOR.equals(generatorId)) {
                creator.generator(new ClassicSkyblockGenerator());
                creator.generateStructures(false);
            }
            return creator.createWorld();
        } catch (RuntimeException e) {
            logger.log(Level.SEVERE, "Failed to (re)load world '" + name + "'", e);
            return null;
        }
    }
    
    public boolean teleportToWorld(Player player, String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            plugin.logDebug("World " + worldName + " does not exist for teleportation");
            return false;
        }
        
        Location spawnLocation = world.getSpawnLocation();
        player.teleport(spawnLocation);
        plugin.logDebug("Teleported " + player.getName() + " to world " + worldName);
        return true;
    }
    
    public boolean setWorldSpawn(String worldName, Location location) {
        if (worldName == null || worldName.trim().isEmpty() || location == null) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return false;
        }
        
        world.setSpawnLocation(location);
        // Persist the full spawn override (x,y,z,yaw,pitch) through the registry so it survives
        // restarts and is reapplied on auto-load.
        registry.updateSpawn(worldName, new WorldEntry.Spawn(
                location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch()));
        plugin.logDebug("Set spawn for world " + worldName + " to " + location);
        return true;
    }
    
    public boolean resetWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        WorldTypes worldType = worldTypeMap.get(worldName);
        
        if (worldType == null) {
            worldType = WorldTypes.NORMAL;
        }
        
        // Delete and recreate
        if (deleteWorld(worldName)) {
            return createWorld(worldName, worldType);
        }
        
        return false;
    }
    
    public boolean clearWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return false;
        }
        
        // Remove all entities except players. This already covers dropped items (which are
        // entities), so no separate item-removal pass is needed.
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof Player)) {
                entity.remove();
            }
        }

        plugin.logDebug("Cleared entities and items from world " + worldName);
        return true;
    }
    
    public boolean saveWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return false;
        }
        
        world.save();
        plugin.logDebug("Saved world " + worldName);
        return true;
    }
    
    public boolean setWorldBorder(String worldName, int borderSize) {
        if (worldName == null || worldName.trim().isEmpty() || borderSize <= 0) {
            return false;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return false;
        }
        
        WorldBorder border = world.getWorldBorder();
        border.setCenter(world.getSpawnLocation());
        // Widen BEFORE multiply so a large radius cannot overflow int (bug fix).
        border.setSize(borderDiameter(borderSize));

        // Persist through the registry so the border survives restarts and auto-load.
        registry.updateBorder(worldName, borderSize);

        plugin.logDebug("Set world border for " + worldName + " to " + borderSize + " blocks radius");
        return true;
    }
    
    public int getWorldBorderRadius(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return -1;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return -1;
        }
        
        WorldBorder border = world.getWorldBorder();
        return (int) (border.getSize() / 2); // Convert diameter back to radius
    }

    public boolean loadWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }
        
        worldName = worldName.trim();
        
        // Check if world already loaded
        if (Bukkit.getWorld(worldName) != null) {
            return true;
        }
        
        // Try to load existing world
        File worldFolder = new File(Bukkit.getWorldContainer(), worldName);
        if (worldFolder.exists() && worldFolder.isDirectory()) {
            // If the registry already knows this world (e.g. a skyblock world), honor its stored
            // generator/environment on reload; otherwise adopt it as a NORMAL world.
            WorldEntry entry = registry.get(worldName);
            World.Environment environment = entry != null ? entry.getEnvironment() : World.Environment.NORMAL;
            String generatorId = entry != null ? entry.getGenerator() : null;

            World world = reloadWorld(worldName, environment, generatorId);
            if (world != null) {
                managedWorlds.add(worldName);

                // Bug #8: record the world TYPE in the registry so `info` shows the real type,
                // not UNKNOWN. Unknown on-disk worlds adopt as NORMAL with no generator.
                if (entry == null) {
                    registry.register(new WorldEntry(
                            worldName, WorldTypes.NORMAL, world.getEnvironment(), null,
                            -1, null, null, true));
                    worldTypeMap.put(worldName, WorldTypes.NORMAL);
                } else {
                    worldTypeMap.put(worldName, entry.getType());
                }

                plugin.logDebug("Loaded world " + worldName);
                return true;
            }
        }

        return false;
    }
    
    public List<String> getWorldList() {
        List<String> worlds = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            worlds.add(world.getName());
        }
        return worlds;
    }
    
    public WorldInfo getWorldInfo(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return null;
        }
        
        worldName = worldName.trim();
        World world = Bukkit.getWorld(worldName);
        
        if (world == null) {
            return null;
        }

        // Prefer the registry's persisted type so `info` reflects what was created, even after a
        // restart; fall back to the legacy in-memory map for anything not yet in the registry.
        WorldEntry entry = registry.get(worldName);
        WorldTypes type = entry != null ? entry.getType() : worldTypeMap.get(worldName);
        return new WorldInfo(world, type);
    }
    
    public void saveAllWorlds() {
        for (World world : Bukkit.getWorlds()) {
            world.save();
        }
        plugin.logDebug("Saved all worlds");
    }
    
    public void reloadConfig() {
        // Reload any world-specific configuration
        plugin.logDebug("WorldManager configuration reloaded");
    }
    
    /**
     * Populate skyblock world with chests and other features after generation
     * @param world The skyblock world to populate
     * @param worldType The type of skyblock world
     */
    private void populateSkyblockWorld(World world, WorldTypes worldType) {
        Random random = new Random(world.getSeed());
        
        switch (worldType) {
            case SKYBLOCK_CLASSIC:
                new ClassicSkyblockGenerator().populateIsland(world, random, 0, 0);
                break;
            default:
                // Do nothing for other world types
                break;
        }
    }
    
    /**
     * Recursively delete a world folder using {@link Files#walkFileTree}, deleting children
     * before their parent directory. Every {@link IOException} is handled honestly: any failure
     * is logged and the method returns {@code false}, so the caller never treats a partial delete
     * as success. A missing folder is treated as "nothing to do" (already gone -> success).
     *
     * <p>This performs real file I/O and is intended to run off the main thread.
     */
    private boolean deleteWorldFolder(Path folder) {
        if (folder == null) {
            return false;
        }
        if (!Files.exists(folder)) {
            return true; // already gone; nothing to delete
        }
        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
            return !Files.exists(folder);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to delete world folder " + folder, e);
            return false;
        }
    }
    
    public static class WorldInfo {
        private final String name;
        private final String type;
        private final int playerCount;
        private final long seed;
        private final World.Environment environment;
        private final boolean hasSpawn;
        private final Location spawnLocation;
        private final int borderRadius;
        private final boolean hasBorder;
        
        public WorldInfo(World world, WorldTypes worldType) {
            this.name = world.getName();
            this.type = worldType != null ? worldType.name() : "UNKNOWN";
            this.playerCount = world.getPlayers().size();
            this.seed = world.getSeed();
            this.environment = world.getEnvironment();
            this.spawnLocation = world.getSpawnLocation();
            this.hasSpawn = spawnLocation != null;
            
            // Get world border info
            WorldBorder border = world.getWorldBorder();
            double borderSize = border.getSize();
            // Default world border size is usually 60,000,000 blocks diameter
            if (borderSize < 60000000) {
                this.hasBorder = true;
                this.borderRadius = (int) (borderSize / 2);
            } else {
                this.hasBorder = false;
                this.borderRadius = -1;
            }
        }
        
        public String getName() { return name; }
        public String getType() { return type; }
        public int getPlayerCount() { return playerCount; }
        public long getSeed() { return seed; }
        public World.Environment getEnvironment() { return environment; }
        public boolean hasSpawn() { return hasSpawn; }
        public Location getSpawnLocation() { return spawnLocation; }
        public int getBorderRadius() { return borderRadius; }
        public boolean hasBorder() { return hasBorder; }
    }
}
