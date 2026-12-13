package org.xpfarm.worldcrud;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.xpfarm.worldcrud.generators.ClassicSkyblockGenerator;
import org.xpfarm.worldcrud.generators.IslandSkyblockGenerator;
import org.xpfarm.worldcrud.generators.WorldGenerators;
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

    /**
     * A synchronous world op (unload/precheck) that runs longer than this on the main thread
     * logs a coarse stall WARNING. The heavy folder I/O runs off-thread; this only catches the
     * remaining main-thread work.
     */
    private static final long MAIN_THREAD_STALL_WARN_MS = 1000L;

    /**
     * The diameter (in blocks) of the vanilla default world border: 59,999,968. A freshly
     * created world reports this from {@code WorldBorder#getSize()} even though no border was
     * ever explicitly set, so it must be recognised as "no custom border".
     */
    static final double VANILLA_DEFAULT_BORDER_DIAMETER = 59_999_968.0;

    /**
     * Slack allowed below {@link #VANILLA_DEFAULT_BORDER_DIAMETER} before a border counts as
     * custom. Absorbs floating-point drift so a value a hair under the default is still treated
     * as the default rather than as a deliberately-set ~30M-radius border.
     */
    private static final double BORDER_DEFAULT_TOLERANCE = 1.0;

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
     * Whether {@code diameter} represents a genuinely-set custom world border rather than the
     * vanilla default. Every default world reports {@link #VANILLA_DEFAULT_BORDER_DIAMETER}
     * (59,999,968) from {@code WorldBorder#getSize()}; the old {@code < 60000000} test flagged
     * that as a ~29,999,984-block custom border on every normal world. Anything at or above the
     * default (within {@link #BORDER_DEFAULT_TOLERANCE}) is "no custom border"; only a
     * genuinely-smaller diameter counts as custom. Pure and unit-tested.
     */
    static boolean isCustomBorder(double diameter) {
        return diameter < VANILLA_DEFAULT_BORDER_DIAMETER - BORDER_DEFAULT_TOLERANCE;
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
        return createWorld(worldName, worldType, WorldGenerators.idFor(worldType), borderSize);
    }

    /**
     * Create a world with an explicit, already-resolved generator id rather than recomputing it
     * from {@code worldType} via {@link WorldGenerators#idFor(WorldTypes)}. This is the seam that
     * lets a MANDELBROT preset/seed (e.g. {@code MANDELBROT:seahorse}) flow through create and
     * reset without being flattened back to the classic default; every other setting stays keyed on
     * {@code worldType} as before. {@link #createWorld(String, WorldTypes, int)} delegates here with
     * {@code WorldGenerators.idFor(worldType)} so existing callers are unaffected.
     */
    public boolean createWorld(String worldName, WorldTypes worldType, String generatorId, int borderSize) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }

        worldName = worldName.trim();

        // Strict name rule for anything new on disk: no path segments, no reserved names.
        if (!WorldNames.isValidNewName(worldName)) {
            logger.warning("Refusing to create world with invalid name '" + worldName + "'. "
                    + WorldNames.newNameRule());
            return false;
        }
        return createWorldUnchecked(worldName, worldType, generatorId, borderSize);
    }

    /**
     * Create body shared by {@link #createWorld(String, WorldTypes, String, int)} (after the strict
     * new-name check) and {@link #resetWorld} (which recreates an EXISTING world whose legacy name
     * may predate the strict rule, so it only requires {@link WorldNames#isSafeExistingName}).
     */
    private boolean createWorldUnchecked(String worldName, WorldTypes worldType, String generatorId, int borderSize) {
        if (!WorldNames.isSafeExistingName(worldName)) {
            return false;
        }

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
            World.Environment environment = World.Environment.NORMAL;
            creator.environment(environment);

            // Attach the custom generator (if any) that matches the requested id. NORMAL yields a
            // null id (plain terrain); SKYBLOCK_CLASSIC, FLAT, SKYBLOCK_ISLAND and MANDELBROT attach
            // their generators and disable structures. The id (verbatim, including any MANDELBROT
            // preset/seed suffix) is persisted so auto-load can reattach the same generator.
            WorldGenerators.attach(creator, generatorId);
            if (generatorId != null) {
                plugin.logDebug("Creating world " + worldName + " with custom generator " + generatorId);
            }

            World world = creator.createWorld();
            if (world != null) {
                // For skyblock worlds, we need to populate the spawn chunk with chests and other features
                if (worldType == WorldTypes.SKYBLOCK_CLASSIC || worldType == WorldTypes.SKYBLOCK_ISLAND) {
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

                // M2: drop a type/generator marker inside the world folder so a later `reconnect`
                // can auto-detect this world's real type if it is ever orphaned (registry lost or
                // the folder copied elsewhere). Best-effort — a marker write must never fail create.
                new WorldMarker(worldType, generatorId).write(world.getWorldFolder(), logger);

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
     * The primary (first-loaded) world's name, or {@code null} when no server is running. Used to
     * anchor the Paper dimension layout ({@code <primary>/dimensions/minecraft/<name>}) so on-disk
     * checks resolve worlds stored as dimensions, not only classic top-level folders.
     */
    private String primaryWorldName() {
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0).getName();
    }

    /**
     * Whether a real world folder already exists on disk for {@code name}. Recognises a world
     * folder in EITHER layout — the classic {@code <container>/<name>} and the Paper dimension
     * layout {@code <container>/<primary>/dimensions/minecraft/<name>} — via
     * {@link WorldFolders#resolveExisting}, which looks for world markers (a {@code level.dat},
     * a {@code region}/{@code data} directory, or {@code paper-world.yml}). Used by
     * {@code createWorld} and the rename-target guard so a create/rename cannot silently adopt a
     * pre-existing folder under the wrong type/generator.
     */
    private boolean worldFolderExistsOnDisk(String name) {
        return WorldFolders.resolveExisting(Bukkit.getWorldContainer(), primaryWorldName(), name) != null;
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

        // Containment pre-check BEFORE unloading, so a refused delete leaves the world online.
        if (!insideWorldContainer(world.getWorldFolder().toPath(), "delete")) {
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

        // The rename target is a NEW folder name: apply the strict rule.
        if (!WorldNames.isValidNewName(newName)) {
            logger.warning("Refusing to rename to invalid world name '" + newName + "'. "
                    + WorldNames.newNameRule());
            return false;
        }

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

        File oldFolder = world.getWorldFolder();
        File newFolder = new File(oldFolder.getParent(), newName);
        World.Environment environment = world.getEnvironment();

        // Containment pre-check BEFORE unloading, so a refused rename leaves the world online.
        if (!insideWorldContainer(oldFolder.toPath(), "move")
                || !insideWorldContainer(newFolder.toPath(), "move")) {
            return false;
        }

        // Teleport players out
        Location spawnLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        for (Player player : world.getPlayers()) {
            player.teleport(spawnLocation);
        }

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
     * Containment guard run before every folder move and recursive delete: the real path must be
     * strictly inside the server world container ({@link WorldNames#isContained}). Logs SEVERE and
     * answers {@code false} otherwise, so a hostile name or a symlinked folder can never make
     * WorldCRUD touch files outside the world container.
     */
    private boolean insideWorldContainer(Path path, String action) {
        File worldContainer = Bukkit.getWorldContainer();
        if (WorldNames.isContained(worldContainer.toPath(), path)) {
            return true;
        }
        logger.severe("Refusing to " + action + " '" + path + "': it is not inside the world container "
                + worldContainer + ".");
        return false;
    }

    /**
     * Move a world folder, preferring an atomic move and falling back to a recursive
     * copy-then-delete when the source and destination are on different filesystems (or the OS
     * cannot move atomically). Returns {@code true} only on a fully completed move.
     */
    private boolean moveWorldFolder(Path source, Path target) {
        if (!insideWorldContainer(source, "move") || !insideWorldContainer(target, "move")) {
            return false;
        }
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
            WorldGenerators.attach(creator, generatorId);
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
    
    /**
     * Non-lossy reset: regenerate a world's terrain while preserving its persisted identity.
     *
     * <p>Unlike the old "delete + create with defaults", this recreates the world from the
     * REGISTRY entry — the real type/generator/border/spawn/difficulty are snapshotted BEFORE the
     * delete and re-applied afterward, so a skyblock world (or a world adopted via {@code load},
     * which now carries a recorded type — Task 5 #8) resets to its real identity rather than
     * silently becoming a default NORMAL world.
     *
     * <p><b>Async handling (approach a).</b> {@link #deleteWorld} deletes the folder off-thread
     * and {@link #createWorld} refuses a name whose folder still exists on disk, so a naive
     * delete-then-create would race. Reset instead deletes the folder <em>synchronously</em> here
     * (reusing {@link #deleteWorldFolder}) and recreates only once the folder is confirmed gone —
     * no window in which {@code createWorld}'s on-disk guard can trip. Reset is an occasional admin
     * command, so the brief main-thread I/O is an acceptable trade for a simple, correct ordering.
     *
     * <p><b>Failure contract.</b> If the synchronous folder delete fails, the world is reloaded
     * from its snapshot and {@code false} is returned — nothing is lost. If the delete succeeds but
     * the recreate fails, a SEVERE line is logged and a single best-effort recreate is retried;
     * should that also fail the world is reported gone (folder was regenerable terrain, and its
     * registry entry is retained so the world can be re-created or reconnected). Callers get
     * {@code false} and an operator sees exactly what happened in the log.
     */
    public boolean resetWorld(String worldName) {
        if (worldName == null || worldName.trim().isEmpty()) {
            return false;
        }

        final String name = worldName.trim();

        // Core guard (bug #3): never wipe a server core world.
        if (registry.isCore(name)) {
            plugin.logDebug("Refusing to reset core world: " + name);
            return false;
        }

        World world = Bukkit.getWorld(name);
        if (world == null) {
            plugin.logDebug("World " + name + " is not loaded; cannot reset");
            return false;
        }

        // Containment pre-check BEFORE unloading, so a refused reset leaves the world online.
        if (!WorldNames.isSafeExistingName(name)
                || !insideWorldContainer(world.getWorldFolder().toPath(), "delete")) {
            return false;
        }

        // Snapshot the persisted identity BEFORE deleting so we recreate from the entry, not from
        // scratch with defaults. Fall back to the in-memory type map for anything not yet in the
        // registry.
        WorldEntry snapshot = registry.get(name);
        WorldTypes worldType = snapshot != null ? snapshot.getType() : worldTypeMap.get(name);
        if (worldType == null) {
            worldType = WorldTypes.NORMAL;
        }
        int borderRadius = snapshot != null ? snapshot.getBorderRadius() : -1;
        WorldEntry.Spawn spawn = snapshot != null ? snapshot.getSpawn() : null;
        Difficulty difficulty = snapshot != null ? snapshot.getDifficulty() : null;
        boolean autoLoad = snapshot != null ? snapshot.isAutoLoad() : true;
        World.Environment environment = snapshot != null ? snapshot.getEnvironment() : world.getEnvironment();
        String generatorId = snapshot != null ? snapshot.getGenerator() : WorldGenerators.idFor(worldType);

        // --- Synchronous main-thread section: teleport out + unload. Timed for a stall warning.
        long start = System.currentTimeMillis();
        Location spawnLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        for (Player player : world.getPlayers()) {
            player.teleport(spawnLocation);
            plugin.sendMessage(player, "You have been teleported out of " + name + " as it's being reset", NamedTextColor.YELLOW);
        }

        File worldFolder = world.getWorldFolder();
        boolean unloaded = Bukkit.unloadWorld(world, false);
        long elapsed = System.currentTimeMillis() - start;
        if (elapsed > MAIN_THREAD_STALL_WARN_MS) {
            logger.warning("resetWorld unload for '" + name + "' blocked the main thread for "
                    + elapsed + " ms (threshold " + MAIN_THREAD_STALL_WARN_MS + " ms)");
        }
        if (!unloaded) {
            plugin.logDebug("Failed to unload world " + name + " for reset");
            return false;
        }

        // Delete the folder SYNCHRONOUSLY (approach a) so createWorld's on-disk guard cannot trip.
        if (!deleteWorldFolder(worldFolder.toPath())) {
            logger.severe("Failed to delete world folder for reset of '" + name
                    + "'; reloading the original world so it is not left offline.");
            reloadWorld(name, environment, generatorId);
            return false;
        }

        // Recreate from the snapshot. createWorld re-registers a fresh entry with the correct
        // type/generator/border and re-populates a skyblock island. Pass the snapshotted
        // generatorId explicitly (not WorldGenerators.idFor(worldType)) so a MANDELBROT world's
        // preset/seed round-trips through reset instead of dropping to the classic default; for
        // every other type generatorId already equals idFor(worldType), so this is unchanged.
        if (!createWorldUnchecked(name, worldType, generatorId, borderRadius > 0 ? borderRadius : -1)) {
            logger.severe("Reset of '" + name + "': folder deleted but recreate failed; "
                    + "retrying once from snapshot.");
            if (!createWorldUnchecked(name, worldType, generatorId, borderRadius > 0 ? borderRadius : -1)) {
                logger.severe("Reset of '" + name + "' FAILED: world could not be recreated and is "
                        + "now gone. Its registry entry is retained; re-create or reconnect it.");
                return false;
            }
        }

        // Re-apply the settings createWorld does not carry: spawn override and difficulty. Keep the
        // registry entry in step so the reset preserves the world's persisted settings.
        World reset = Bukkit.getWorld(name);
        if (reset != null) {
            if (spawn != null) {
                reset.setSpawnLocation(new Location(
                        reset, spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw(), spawn.getPitch()));
                registry.updateSpawn(name, spawn);
            }
            if (difficulty != null) {
                reset.setDifficulty(difficulty);
                registry.updateDifficulty(name, difficulty);
            }
        }
        // Preserve the original auto-load flag (createWorld defaults it to true).
        if (!autoLoad) {
            registry.setAutoLoad(name, false);
        }

        plugin.logDebug("Reset world " + name + " (type " + worldType + ")");
        return true;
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
        double diameter = border.getSize();
        // Bug #5: a default world reports the vanilla 59,999,968 diameter even though no border
        // was set. Report -1 ("none") for the default instead of a bogus ~30M radius.
        if (!isCustomBorder(diameter)) {
            return -1;
        }
        return (int) (diameter / 2); // Convert diameter back to radius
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
        
        // Try to load existing world. Resolve across both layouts (classic + Paper dimension) so a
        // world stored as a dimension is recognised, not only a classic top-level folder.
        File worldFolder = WorldFolders.resolveExisting(
                Bukkit.getWorldContainer(), primaryWorldName(), worldName);
        if (worldFolder != null) {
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

    // ------------------------------------------------------------------ reconnect (M2, #05)

    /** Outcome of a single-world {@code /worldcrud reconnect <name> [type]}. */
    public enum ReconnectStatus {
        /** An orphaned folder was adopted into the registry and loaded. */
        ADOPTED,
        /** A registered world's type/generator was corrected (and reloaded). */
        CORRECTED,
        /** Nothing to do — already registered with the right type and loaded. */
        ALREADY_OK,
        /** A core world; its type is never changed by reconnect. */
        CORE,
        /** The world is in the registry but its folder is gone; use {@code forget}. */
        MISSING,
        /** No orphan folder and no registry entry by that name. */
        NOT_FOUND,
        /** The action was attempted but the world load/reload failed (see logs). */
        FAILED
    }

    /** Result of a single-world reconnect: the {@link ReconnectStatus} and the resolved type. */
    public record ReconnectResult(ReconnectStatus status, WorldTypes type) {
    }

    /** Outcome of {@code /worldcrud forget <name>}. */
    public enum ForgetStatus {
        /** The missing entry was removed from the registry. */
        FORGOTTEN,
        /** Not in the registry. */
        NOT_REGISTERED,
        /** A core world; never forgotten. */
        CORE,
        /** The world is not missing (its folder exists / it is loaded); use {@code delete} instead. */
        PRESENT
    }

    /**
     * Reconcile the registry against disk and return the {@link ReconnectReport} (orphaned /
     * missing / type-mismatched). Reuses M1's layout-aware resolver via {@link WorldReconciler}.
     * Read-only — does not mutate anything.
     */
    public ReconnectReport scanForReconnect() {
        return WorldReconciler.discover(
                Bukkit.getWorldContainer(), primaryWorldName(), registry.all(), loadedWorldNames());
    }

    private Set<String> loadedWorldNames() {
        Set<String> names = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            names.add(world.getName());
        }
        return names;
    }

    /**
     * The generator id to persist/reattach for a world type. Delegates to the shared
     * {@link WorldGenerators} registry (introduced with the FLAT generator) so reconnect/adopt use
     * the same source of truth as create and auto-load — SKYBLOCK_CLASSIC and FLAT both map to their
     * generator ids, NORMAL to {@code null} (plain terrain), and the paths can never drift.
     */
    static String generatorFor(WorldTypes type) {
        return WorldGenerators.idFor(type);
    }

    /**
     * Adopt an orphaned world folder: register it under the given type/generator and load it with
     * the correct generator attached. Non-destructive — loads and registers only. Returns whether
     * the world is now loaded.
     */
    public boolean adoptOrphan(String name, WorldTypes type, String generator) {
        if (name == null || name.isBlank()) {
            return false;
        }
        registry.register(new WorldEntry(
                name, type, World.Environment.NORMAL, generator, -1, null, null, true));
        worldTypeMap.put(name, type);
        managedWorlds.add(name);
        if (Bukkit.getWorld(name) != null) {
            return true; // already loaded
        }
        World world = reloadWorld(name, World.Environment.NORMAL, generator);
        if (world != null) {
            plugin.logDebug("Reconnect adopted orphan '" + name + "' as " + type);
            return true;
        }
        logger.severe("Reconnect: adopted '" + name + "' into the registry but failed to load it.");
        return false;
    }

    /**
     * Correct a registered world's type/generator so the change actually takes effect (e.g. a
     * skyblock world loaded as NORMAL gets its generator): reloads the world when it is loaded, or
     * loads it when it is dormant, then persists the new type. Non-destructive — unload saves the
     * world (save=true); no file is deleted or moved.
     *
     * <p>Refuses a core world (they are never reconfigured by reconnect). The registry is only
     * rewritten <b>after</b> a successful (re)load, so a failed reload never leaves the registry
     * disagreeing with the running world; on an unload-then-failed-reload the world is reloaded with
     * its original generator so it is not left stranded offline. Returns whether the world is loaded
     * with the corrected type afterward.
     */
    public boolean correctType(String name, WorldTypes type, String generator) {
        if (name == null || name.isBlank() || !registry.contains(name)) {
            return false;
        }
        if (registry.isCore(name)) {
            logger.warning("Reconnect: refusing to change the type of core world '" + name + "'.");
            return false;
        }

        WorldEntry entry = registry.get(name);
        String oldGenerator = entry != null ? entry.getGenerator() : null;
        World loaded = Bukkit.getWorld(name);
        World.Environment environment = loaded != null
                ? loaded.getEnvironment()
                : (entry != null ? entry.getEnvironment() : World.Environment.NORMAL);

        boolean wasUnloaded = false;
        if (loaded != null) {
            // Teleport players out, unload (saving), then reload with the correct generator so the
            // generator is actually attached. No file is deleted or moved.
            Location spawnLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
            for (Player player : loaded.getPlayers()) {
                player.teleport(spawnLocation);
                plugin.sendMessage(player, "You were moved out of " + name
                        + " while it is reconnected with its correct type", NamedTextColor.YELLOW);
            }
            if (!Bukkit.unloadWorld(loaded, true)) {
                logger.severe("Reconnect: could not unload '" + name
                        + "' to reattach its generator; registry left unchanged.");
                return false;
            }
            wasUnloaded = true;
        }

        World world = reloadWorld(name, environment, generator);
        if (world == null) {
            logger.severe("Reconnect: failed to (re)load '" + name
                    + "' after correcting its type; registry left unchanged.");
            if (wasUnloaded) {
                // Restore the world with its ORIGINAL generator so it is not stranded offline.
                if (reloadWorld(name, environment, oldGenerator) == null) {
                    logger.severe("Reconnect: could not restore '" + name
                            + "' to its previous state; manual intervention may be required.");
                }
            }
            return false;
        }

        // Persist only after a confirmed successful (re)load.
        registry.updateType(name, type, generator);
        worldTypeMap.put(name, type);
        managedWorlds.add(name);
        plugin.logDebug("Reconnect corrected '" + name + "' to " + type);
        return true;
    }

    /**
     * Single-world reconnect for {@code /worldcrud reconnect <name> [type]}. Resolves the world's
     * category from a fresh scan and adopts (orphan) or corrects (registered) it. An explicit
     * {@code type} overrides marker/registry detection; a {@code null} type falls back to the
     * marker (orphan/mismatch) and, absent one, leaves a registered world unchanged.
     */
    public ReconnectResult reconnectWorld(String name, WorldTypes explicitType) {
        if (name == null || name.isBlank()) {
            return new ReconnectResult(ReconnectStatus.NOT_FOUND, null);
        }
        ReconnectReport report = scanForReconnect();

        for (ReconnectReport.Orphan orphan : report.orphaned()) {
            if (orphan.name().equals(name)) {
                WorldTypes type = explicitType != null ? explicitType : orphan.detectedType();
                // Accepted degradation: an explicit reconnect type override resolves via
                // generatorFor(type), which yields the bare MANDELBROT id — a MANDELBROT preset/seed
                // is NOT preserved through an explicit override (only through marker-driven
                // detection below). Not in scope for this task; do not "fix" here.
                String generator = explicitType != null
                        ? generatorFor(type)
                        : orphan.detectedGenerator();
                boolean ok = adoptOrphan(name, type, generator);
                return new ReconnectResult(ok ? ReconnectStatus.ADOPTED : ReconnectStatus.FAILED, type);
            }
        }

        if (!registry.contains(name)) {
            return new ReconnectResult(ReconnectStatus.NOT_FOUND, null);
        }
        if (registry.isCore(name)) {
            // Core worlds are always registered and force-loaded; reconnect never reconfigures them.
            return new ReconnectResult(ReconnectStatus.CORE, registry.get(name).getType());
        }
        if (report.missing().contains(name)) {
            return new ReconnectResult(ReconnectStatus.MISSING, null);
        }

        WorldEntry entry = registry.get(name);
        WorldTypes type;
        String generator;
        if (explicitType != null) {
            type = explicitType;
            generator = generatorFor(type); // same accepted degradation as the orphan branch above
        } else {
            ReconnectReport.Mismatch mismatch = report.mismatched().stream()
                    .filter(m -> m.name().equals(name)).findFirst().orElse(null);
            if (mismatch == null) {
                return new ReconnectResult(ReconnectStatus.ALREADY_OK, entry.getType());
            }
            type = mismatch.detectedType();
            generator = mismatch.detectedGenerator();
        }

        if (type == entry.getType() && java.util.Objects.equals(generator, entry.getGenerator())) {
            return new ReconnectResult(ReconnectStatus.ALREADY_OK, type);
        }
        boolean ok = correctType(name, type, generator);
        return new ReconnectResult(ok ? ReconnectStatus.CORRECTED : ReconnectStatus.FAILED, type);
    }

    /**
     * Remove a <b>missing</b> world from the registry ({@code /worldcrud forget <name>}). Refuses a
     * core world, a world that is not registered, and a world whose folder still exists (that is a
     * {@code delete}, not a {@code forget}). Never touches files.
     */
    public ForgetStatus forgetWorld(String name) {
        if (name == null || name.isBlank() || !registry.contains(name)) {
            return ForgetStatus.NOT_REGISTERED;
        }
        if (registry.isCore(name)) {
            return ForgetStatus.CORE;
        }
        if (Bukkit.getWorld(name) != null || worldFolderExistsOnDisk(name)) {
            return ForgetStatus.PRESENT;
        }
        registry.remove(name);
        worldTypeMap.remove(name);
        managedWorlds.remove(name);
        plugin.logDebug("Forgot missing world '" + name + "'");
        return ForgetStatus.FORGOTTEN;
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
            case SKYBLOCK_ISLAND:
                new IslandSkyblockGenerator().populateIsland(world, random, 0, 0);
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
        if (!insideWorldContainer(folder, "delete")) {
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
            
            // Get world border info. The vanilla default diameter (59,999,968) must NOT be
            // reported as a custom border — see WorldManager.isCustomBorder (bug #5).
            WorldBorder border = world.getWorldBorder();
            double borderSize = border.getSize();
            if (isCustomBorder(borderSize)) {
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
