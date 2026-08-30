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
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;

import java.util.Random;

/**
 * A genuine superflat generator for WorldCRUD's shared creative world.
 *
 * <p>Milestone 1 removed the <em>fake</em> {@code FLAT} type (an alias that silently fell back to
 * NORMAL terrain). This is the real thing: every chunk is a flat plane of one bedrock layer, two
 * dirt layers, and a grass cap at the very bottom of the world — the classic "Grass" superflat
 * preset — with pure air above. Unlike {@link SkyblockGenerator}, which only fills the spawn chunk
 * and leaves the rest void, this fills <em>every</em> chunk so builders always have solid ground.
 *
 * <p>Registered under the generator id {@code FLAT} (see {@code WorldRegistry}/{@code WorldManager}),
 * which is what reattaches it on auto-load after a restart, exactly as the skyblock generator is.
 */
public final class FlatChunkGenerator extends ChunkGenerator {

    /** Layers laid down from the world floor up: bedrock, dirt, dirt, grass. Index 0 == minHeight. */
    private static final Material[] LAYERS = {
            Material.BEDROCK,
            Material.DIRT,
            Material.DIRT,
            Material.GRASS_BLOCK,
    };

    /** The Y of the grass surface, relative to the world floor. Players stand at {@code +1}. */
    static final int SURFACE_OFFSET = LAYERS.length - 1;

    @Override
    public void generateNoise(@NotNull WorldInfo worldInfo, @NotNull Random random,
                              int chunkX, int chunkZ, @NotNull ChunkData chunkData) {
        int floor = chunkData.getMinHeight();
        for (int layer = 0; layer < LAYERS.length; layer++) {
            int y = floor + layer;
            if (y >= chunkData.getMaxHeight()) {
                break;
            }
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    chunkData.setBlock(x, y, z, LAYERS[layer]);
                }
            }
        }
    }

    @Override
    public boolean shouldGenerateNoise() {
        // MUST be false: when true, Paper runs vanilla noise (a full stone column to sea level)
        // *in addition* to this generator, and our four bottom layers only overwrite its floor —
        // leaving vanilla stone standing above the grass cap. False disables vanilla noise so the
        // chunk is exactly the flat layers placed in generateNoise, with pure air above.
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return false;
    }

    @Override
    public boolean shouldGenerateBedrock() {
        return false; // the bedrock layer is placed explicitly in generateNoise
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

    /**
     * Spawn on top of the grass at the world origin (one block above the surface so the player is
     * never inside a block). Anchored to the world floor so it is correct regardless of the build's
     * min-height.
     */
    @Override
    public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
        int surface = world.getMinHeight() + SURFACE_OFFSET;
        return new Location(world, 0.5, surface + 1.0, 0.5);
    }
}
