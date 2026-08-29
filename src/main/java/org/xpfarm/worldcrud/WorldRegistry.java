/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.xpfarm.worldcrud.generators.ClassicSkyblockGenerator;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persistent, write-through registry of every world WorldCRUD knows about.
 *
 * <p>The registry is the source of truth: {@code worlds.yml} in the plugin data folder is
 * rewritten on every mutation and a safety save runs on disable. On first boot the registry
 * adopts the worlds already present on disk; on every boot it auto-loads the worlds it holds,
 * which is what makes a runtime-created world survive a server restart.
 *
 * <p>The pure serialization surface ({@link #load()}, {@link #save()},
 * {@link #coreWorldNames(String)}) is server-free and unit-tested. Adoption and auto-load use
 * Bukkit statics and are runtime-verified at gate 7a.
 */
public final class WorldRegistry {

    private static final String NETHER_SUFFIX = "_nether";
    private static final String END_SUFFIX = "_the_end";
    private static final String SKYBLOCK_GENERATOR = "SKYBLOCK_CLASSIC";

    private final Map<String, WorldEntry> entries = new ConcurrentHashMap<>();
    private final File worldsFile;
    private final Logger logger;
    private final WorldCRUDPlugin plugin; // nullable (null in server-free tests)

    /** Server-free constructor used by tests and the plugin constructor. */
    public WorldRegistry(File worldsFile, Logger logger) {
        this.worldsFile = worldsFile;
        this.logger = logger;
        this.plugin = null;
    }

    /** Runtime constructor: worlds.yml lives in the plugin data folder. */
    public WorldRegistry(WorldCRUDPlugin plugin) {
        this.worldsFile = new File(plugin.getDataFolder(), "worlds.yml");
        this.logger = plugin.getLogger();
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ persistence

    /**
     * Load the registry from {@code worlds.yml}. A missing file yields an empty registry.
     * Uses {@link YamlConfiguration#loadConfiguration(File)}, which is server-free.
     */
    public void load() {
        entries.clear();
        if (worldsFile == null || !worldsFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(worldsFile);
        ConfigurationSection worlds = yaml.getConfigurationSection("worlds");
        if (worlds == null) {
            return;
        }
        for (String name : worlds.getKeys(false)) {
            ConfigurationSection section = worlds.getConfigurationSection(name);
            Map<String, Object> map = section != null ? sectionToMap(section) : Collections.emptyMap();
            try {
                entries.put(name, WorldEntry.fromMap(name, map));
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Skipping malformed worlds.yml entry '" + name + "'", e);
            }
        }
    }

    /**
     * Rewrite {@code worlds.yml} from the in-memory map. Called on every mutation and as a
     * safety save on disable. I/O failure is logged SEVERE and swallowed — a registry write
     * must never throw out of a command or the lifecycle.
     */
    public void save() {
        if (worldsFile == null) {
            return;
        }
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            for (Map.Entry<String, WorldEntry> e : entries.entrySet()) {
                yaml.set("worlds." + e.getKey(), e.getValue().toMap());
            }
            File parent = worldsFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            yaml.save(worldsFile);
        } catch (IOException | RuntimeException e) {
            logger.log(Level.SEVERE, "Failed to write worlds.yml", e);
        }
    }

    /** Recursively flatten a ConfigurationSection into a plain nested map for pure parsing. */
    private static Map<String, Object> sectionToMap(ConfigurationSection section) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            Object value = section.get(key);
            if (value instanceof ConfigurationSection child) {
                map.put(key, sectionToMap(child));
            } else {
                map.put(key, value);
            }
        }
        return map;
    }

    // ------------------------------------------------------------------ adoption

    /** Core dimension folder names in the Paper dimension layout; these map to the core worlds
     * (overworld/the_nether/the_end) that are adopted via the loaded-worlds path, not to distinct
     * registry names, so the on-disk scan must never register them as separate worlds. */
    private static final Set<String> CORE_DIMENSION_NAMES = Set.of("overworld", "the_nether", "the_end");

    /**
     * First-boot adoption: scan for real world folders and register any not already known, then
     * adopt any currently-loaded worlds too. Scans BOTH the classic top-level of
     * {@link Bukkit#getWorldContainer()} AND the Paper dimension root
     * ({@code <primary>/dimensions/minecraft}); a directory counts as a world when it carries a
     * world marker (see {@link WorldFolders#looksLikeWorldFolder}). Core dimension folder names
     * ({@code overworld}/{@code the_nether}/{@code the_end}) are skipped — they belong to the core
     * worlds adopted via the loaded-worlds path. Persists afterward. Runtime-only (Bukkit statics).
     *
     * @return number of worlds newly registered
     */
    public int adoptOnDiskWorlds() {
        int adopted = 0;
        File container = Bukkit.getWorldContainer();
        adopted += adoptFromDir(container, false); // classic top-level
        adopted += adoptFromDir(WorldFolders.dimensionsDir(container, primaryWorldName()), true);
        adopted += adoptLoadedWorlds(false);
        save();
        return adopted;
    }

    /**
     * Register every {@link WorldFolders#looksLikeWorldFolder} child of {@code parent} not already
     * known. When {@code skipCoreDimensions} is set, the core dimension folder names are ignored so
     * the dimension scan never double-registers a core world under a dimension alias.
     */
    private int adoptFromDir(File parent, boolean skipCoreDimensions) {
        if (parent == null) {
            return 0;
        }
        File[] children = parent.listFiles(File::isDirectory);
        if (children == null) {
            return 0;
        }
        int adopted = 0;
        for (File dir : children) {
            String name = dir.getName();
            if (skipCoreDimensions && CORE_DIMENSION_NAMES.contains(name)) {
                continue;
            }
            if (entries.containsKey(name)) {
                continue;
            }
            if (!WorldFolders.looksLikeWorldFolder(dir)) {
                continue; // not a real world folder
            }
            entries.put(name, new WorldEntry(
                    name, WorldTypes.NORMAL, World.Environment.NORMAL, null, -1, null, null, true));
            adopted++;
        }
        return adopted;
    }

    /**
     * The primary (first-loaded) world's name, or {@code null} when no server is running. Anchors
     * the Paper dimension layout for {@link WorldFolders}. Server-free-safe (returns {@code null}
     * rather than throwing when Bukkit is unavailable in tests).
     */
    private String primaryWorldName() {
        try {
            return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0).getName();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Adopt every currently-loaded world not yet registered (covers the core worlds Paper
     * loaded before onEnable). Persists afterward. Runtime-only.
     *
     * @return number of worlds newly registered
     */
    public int adoptLoadedWorlds() {
        int adopted = adoptLoadedWorlds(true);
        if (adopted > 0) {
            save();
        }
        return adopted;
    }

    private int adoptLoadedWorlds(boolean persist) {
        int adopted = 0;
        for (World world : Bukkit.getWorlds()) {
            String name = world.getName();
            if (entries.containsKey(name)) {
                continue;
            }
            entries.put(name, new WorldEntry(
                    name, WorldTypes.NORMAL, world.getEnvironment(), null, -1, null, null, true));
            adopted++;
        }
        if (persist && adopted > 0) {
            save();
        }
        return adopted;
    }

    // ------------------------------------------------------------------ auto-load

    /**
     * Auto-load every {@code autoLoad} entry that is not already loaded. A missing folder is
     * logged and skipped (left for a later {@code reconnect}); it never crashes enable.
     * Reattaches the generator, then applies difficulty, spawn override and border. Runtime-only.
     */
    public AutoLoadResult autoLoadWorlds() {
        int loaded = 0;
        int missing = 0;
        int skipped = 0;
        for (WorldEntry entry : entries.values()) {
            boolean autoLoad = entry.isAutoLoad() || isCore(entry.getName());
            if (!autoLoad) {
                skipped++;
                continue;
            }
            String name = entry.getName();
            if (Bukkit.getWorld(name) != null) {
                skipped++; // already loaded; never double-load
                continue;
            }
            File folder = WorldFolders.resolveExisting(
                    Bukkit.getWorldContainer(), primaryWorldName(), name);
            if (folder == null) {
                logger.warning("World '" + name
                        + "' is registered but its folder is missing; skipping (left for reconnect).");
                missing++;
                continue;
            }
            try {
                World world = loadWorld(entry);
                if (world != null) {
                    applyEntry(world, entry);
                    loaded++;
                } else {
                    skipped++;
                }
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Failed to auto-load world '" + name + "'", e);
                skipped++;
            }
        }
        return new AutoLoadResult(loaded, missing, skipped);
    }

    private World loadWorld(WorldEntry entry) {
        WorldCreator creator = new WorldCreator(entry.getName());
        creator.environment(entry.getEnvironment());
        if (SKYBLOCK_GENERATOR.equals(entry.getGenerator())) {
            creator.generator(new ClassicSkyblockGenerator());
            creator.generateStructures(false);
        }
        return creator.createWorld();
    }

    private void applyEntry(World world, WorldEntry entry) {
        if (entry.getDifficulty() != null) {
            world.setDifficulty(entry.getDifficulty());
        }
        WorldEntry.Spawn spawn = entry.getSpawn();
        if (spawn != null) {
            world.setSpawnLocation(new Location(
                    world, spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw(), spawn.getPitch()));
        }
        int radius = entry.getBorderRadius();
        if (radius > 0) {
            world.getWorldBorder().setCenter(world.getSpawnLocation());
            world.getWorldBorder().setSize((double) radius * 2.0);
        }
    }

    // ------------------------------------------------------------------ core detection

    /** Pure derivation of the three core world names for a given main level name. */
    public static Set<String> coreWorldNames(String mainWorldName) {
        return Set.of(mainWorldName, mainWorldName + NETHER_SUFFIX, mainWorldName + END_SUFFIX);
    }

    /**
     * Whether {@code name} is one of the server's core worlds. Uses the main world's name
     * ({@code Bukkit.getWorlds().get(0)}). Returns {@code false} when no server is running
     * (server-free tests) so it can be called safely from mutation helpers.
     */
    public boolean isCore(String name) {
        try {
            String main = Bukkit.getWorlds().get(0).getName();
            return coreWorldNames(main).contains(name);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ mutation API

    public void register(WorldEntry entry) {
        entries.put(entry.getName(), entry);
        save();
    }

    public void remove(String name) {
        entries.remove(name);
        save();
    }

    public void rename(String oldName, String newName) {
        WorldEntry entry = entries.remove(oldName);
        if (entry != null) {
            entries.put(newName, entry.withName(newName));
        }
        save();
    }

    public void updateType(String name, WorldTypes type, String generator) {
        WorldEntry entry = entries.get(name);
        if (entry != null) {
            entries.put(name, entry.withType(type, generator));
            save();
        }
    }

    public void updateBorder(String name, int radius) {
        WorldEntry entry = entries.get(name);
        if (entry != null) {
            entries.put(name, entry.withBorderRadius(radius));
            save();
        }
    }

    public void updateSpawn(String name, WorldEntry.Spawn spawn) {
        WorldEntry entry = entries.get(name);
        if (entry != null) {
            entries.put(name, entry.withSpawn(spawn));
            save();
        }
    }

    public void updateDifficulty(String name, Difficulty difficulty) {
        WorldEntry entry = entries.get(name);
        if (entry != null) {
            entries.put(name, entry.withDifficulty(difficulty));
            save();
        }
    }

    /** Set auto-load. Core worlds are forced to {@code true} and cannot be made dormant. */
    public void setAutoLoad(String name, boolean autoLoad) {
        WorldEntry entry = entries.get(name);
        if (entry == null) {
            return;
        }
        boolean effective = autoLoad;
        if (!autoLoad && isCore(name)) {
            logger.warning("World '" + name + "' is a core world; keeping auto-load enabled.");
            effective = true;
        }
        entries.put(name, entry.withAutoLoad(effective));
        save();
    }

    // ------------------------------------------------------------------ read API

    public WorldEntry get(String name) {
        return entries.get(name);
    }

    public boolean contains(String name) {
        return entries.containsKey(name);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Unmodifiable snapshot of the registry. */
    public Map<String, WorldEntry> all() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    /** Immutable result of an auto-load pass. */
    public static final class AutoLoadResult {
        public final int loaded;
        public final int missing;
        public final int skipped;

        public AutoLoadResult(int loaded, int missing, int skipped) {
            this.loaded = loaded;
            this.missing = missing;
            this.skipped = skipped;
        }
    }
}
