/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.generators;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Generator for the {@code SKYBLOCK_ISLAND} world type: an aquatic-lagoon survival skyblock with
 * two land islets sharing one lagoon, encouraging early water travel between them.
 *
 * <p>Extends {@link ChunkGenerator} directly (NOT {@link SkyblockGenerator}) because the base
 * class returns {@code shouldGenerateNoise() == true}, which makes Paper run vanilla noise
 * <em>in addition</em> to the generator's own blocks, leaking a stone column under everything.
 * This generator disables every vanilla generation phase and places every block explicitly in
 * {@link #generateNoise}, exactly like {@link FlatChunkGenerator}.
 */
public final class IslandSkyblockGenerator extends ChunkGenerator {

    private static final Logger LOGGER = Logger.getLogger(IslandSkyblockGenerator.class.getName());

    /** Primary islet tree trunk base, offset from the primary center so it never blocks spawn. */
    private static final int TREE_BASE_X = 2;
    private static final int TREE_BASE_Z = 2;

    /** Trunk bottom: one block above the grass cap, i.e. standing on the grass surface. */
    private static final int TREE_TRUNK_BASE_Y = IslandShape.GRASS_Y + 1;

    /** Starter chest location: primary islet grass, one block above the surface. */
    private static final int CHEST_X = -2;
    private static final int CHEST_Y = IslandShape.SPAWN_Y;
    private static final int CHEST_Z = 0;

    @Override
    public void generateNoise(@NotNull WorldInfo worldInfo, @NotNull Random random,
                               int chunkX, int chunkZ, @NotNull ChunkData chunkData) {
        int minHeight = chunkData.getMinHeight();
        int maxHeight = chunkData.getMaxHeight();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int worldX = chunkX * 16 + x;
                int worldZ = chunkZ * 16 + z;
                IslandShape.ColumnType type = IslandShape.classify(worldX, worldZ);

                switch (type) {
                    case PRIMARY_LAND, SECONDARY_LAND -> {
                        setIfInRange(chunkData, x, IslandShape.DIRT_LOW_Y, z, Material.DIRT, minHeight, maxHeight);
                        setIfInRange(chunkData, x, IslandShape.DIRT_LOW_Y + 1, z, Material.DIRT, minHeight, maxHeight);
                        setIfInRange(chunkData, x, IslandShape.DIRT_HIGH_Y, z, Material.DIRT, minHeight, maxHeight);
                        setIfInRange(chunkData, x, IslandShape.GRASS_Y, z, Material.GRASS_BLOCK, minHeight, maxHeight);
                    }
                    case BEACH, WALL -> {
                        // Full-height sand: the shore (BEACH) and the lagoon's retaining ring
                        // (WALL) share the same solid sand column, sealing every water face.
                        for (int y = IslandShape.SAND_FLOOR_Y; y <= IslandShape.WATER_SURFACE_Y; y++) {
                            setIfInRange(chunkData, x, y, z, Material.SAND, minHeight, maxHeight);
                        }
                    }
                    case WATER -> {
                        setIfInRange(chunkData, x, IslandShape.SAND_FLOOR_Y, z, Material.SAND, minHeight, maxHeight);
                        for (int y = IslandShape.SAND_FLOOR_Y + 1; y <= IslandShape.WATER_SURFACE_Y; y++) {
                            setIfInRange(chunkData, x, y, z, Material.WATER, minHeight, maxHeight);
                        }
                    }
                    case VOID -> {
                        // place nothing
                    }
                }
            }
        }
    }

    private static void setIfInRange(ChunkData chunkData, int x, int y, int z, Material material,
                                      int minHeight, int maxHeight) {
        if (y >= minHeight && y < maxHeight) {
            chunkData.setBlock(x, y, z, material);
        }
    }

    @Override
    public boolean shouldGenerateNoise() {
        // MUST be false: true makes Paper run vanilla noise (a stone column) in addition to this
        // generator's blocks, leaking stone under the islets and lagoon floor. See
        // FlatChunkGenerator.shouldGenerateNoise() for the same fix applied there.
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return false;
    }

    @Override
    public boolean shouldGenerateBedrock() {
        return false;
    }

    @Override
    public boolean shouldGenerateCaves() {
        return false;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return false;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return false;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return true;
    }

    @Override
    public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
        return new Location(world, 0.5, IslandShape.SPAWN_Y, 0.5);
    }

    @Override
    public @Nullable BiomeProvider getDefaultBiomeProvider(@NotNull WorldInfo worldInfo) {
        return new IslandBiomeProvider();
    }

    /**
     * Post-generation setup for the primary islet: world spawn, a small oak tree, and the starter
     * chest. Runs on the live world (next tick, main thread) so it can use live block/world APIs
     * that {@link #generateNoise} cannot. Only acts for the chunk containing the primary islet.
     *
     * <p>Every live-world block access is guarded so a populate failure logs but never throws out
     * of the scheduled task.
     */
    public void populateIsland(World world, Random random, int chunkX, int chunkZ) {
        if (chunkX != 0 || chunkZ != 0) {
            return;
        }

        try {
            world.setSpawnLocation(getFixedSpawnLocation(world, random));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "IslandSkyblockGenerator: failed to set world spawn", e);
        }

        try {
            growTree(world);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "IslandSkyblockGenerator: failed to grow starter tree", e);
        }

        try {
            createStarterChest(world);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "IslandSkyblockGenerator: failed to place starter chest", e);
        }
    }

    private void growTree(World world) {
        int x = TREE_BASE_X;
        int z = TREE_BASE_Z;
        int trunkBase = TREE_TRUNK_BASE_Y;
        int wideLeavesY = trunkBase + 2;
        int midLeavesY = trunkBase + 3;
        int topLeafY = trunkBase + 4;

        world.getBlockAt(x, trunkBase, z).setType(Material.OAK_LOG);
        world.getBlockAt(x, trunkBase + 1, z).setType(Material.OAK_LOG);
        world.getBlockAt(x, wideLeavesY, z).setType(Material.OAK_LOG);

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                    continue;
                }
                if (dx == 0 && dz == 0) {
                    continue;
                }
                world.getBlockAt(x + dx, wideLeavesY, z + dz).setType(Material.OAK_LEAVES);
            }
        }

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.getBlockAt(x + dx, midLeavesY, z + dz).setType(Material.OAK_LEAVES);
            }
        }

        world.getBlockAt(x, topLeafY, z).setType(Material.OAK_LEAVES);
    }

    private void createStarterChest(World world) {
        // Fix (gate-7a runtime finding): block.getState() returns a detached snapshot; writing to
        // its getInventory() and calling update() does NOT persist container contents on this
        // Paper build (confirmed live: the chest block placed, but read back with zero items,
        // while a manually setblock-filled chest read back fine -- isolating the bug to this
        // write path). getBlockInventory() targets the live block-entity inventory instead, so no
        // update() call is needed or correct here. Verified at runtime, not unit-testable without
        // a live server.
        Block block = world.getBlockAt(CHEST_X, CHEST_Y, CHEST_Z);
        block.setType(Material.CHEST);

        if (block.getState() instanceof Chest chest) {
            Inventory inv = chest.getBlockInventory();
            inv.clear();
            for (ItemStack item : starterChestContents()) {
                if (item != null && !item.getType().isAir()) {
                    inv.addItem(item);
                }
            }
        }
    }

    private static ItemStack[] starterChestContents() {
        return new ItemStack[] {
                new ItemStack(Material.LAVA_BUCKET, 1),
                new ItemStack(Material.ICE, 2),
                new ItemStack(Material.OAK_SAPLING, 3),
                new ItemStack(Material.BONE_MEAL, 5),
                new ItemStack(Material.BREAD, 5),
                new ItemStack(Material.TURTLE_EGG, 1),
                new ItemStack(Material.WHEAT_SEEDS, 2),
        };
    }
}
