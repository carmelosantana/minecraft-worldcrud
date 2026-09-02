/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.generators.mandelbrot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

/**
 * Generator for the {@code MANDELBROT} world type: fractal terrain shaped by the Mandelbrot
 * set's escape-time, where the world origin sits at the fractal's center and iteration count
 * carves a geode-banded gradient into the surface.
 *
 * <p>Adapted from geobrot's {@code worlds.MandelbrotGenerator} into the WorldCRUD house idiom.
 * Extends {@link ChunkGenerator} directly and disables every vanilla generation phase -- unlike
 * geobrot's original, which left {@link #shouldGenerateNoise()} / {@link #shouldGenerateSurface()}
 * returning {@code true}, letting Paper run vanilla noise <em>in addition</em> to this generator's
 * own blocks and leak a stone column below the Y135 floor. This generator is fully self-contained:
 * it places its own bedrock/dirt/grass/geode column and leaves everything else as void (air),
 * exactly like {@link org.xpfarm.worldcrud.generators.FlatChunkGenerator} and
 * {@link org.xpfarm.worldcrud.generators.IslandSkyblockGenerator}.
 */
public final class MandelbrotChunkGenerator extends ChunkGenerator {

    /** Fixed world-space window (blocks) the fractal is framed across; the set is centered on the world origin. */
    private static final int FRACTAL_WORLD_SIZE = 512;

    private final MandelbrotParams params;
    private final TerrainProfile profile;
    private final GeodePalette palette;

    /**
     * Create a new Mandelbrot generator from explicit fractal parameters, terrain profile, and
     * geode palette.
     */
    public MandelbrotChunkGenerator(MandelbrotParams params, TerrainProfile profile, GeodePalette palette) {
        this.params = params;
        this.profile = profile;
        this.palette = palette;
    }

    /**
     * Bare/no-arg constructor for a bare {@code MANDELBROT} world id. Resolves to the
     * <strong>classic</strong> preset ({@code MandelbrotParams.forParam(null)} == {@code (-0.7, 0, 1.0)}),
     * NOT geobrot's own no-arg default of {@code (0.0, 0.0, 1.0)} -- that was geobrot's origin
     * default, not classic.
     */
    public MandelbrotChunkGenerator() {
        this(MandelbrotParams.forParam(null), TerrainProfile.defaultProfile(), GeodePalette.defaults());
    }

    /**
     * Resolve a {@code /mandel create} (or WorldCRUD-equivalent) argument to a fully configured
     * generator, using the locked default terrain profile and geode palette (WorldCRUD has no
     * config surface for either).
     */
    public static MandelbrotChunkGenerator forParam(String param) {
        return new MandelbrotChunkGenerator(
                MandelbrotParams.forParam(param), TerrainProfile.defaultProfile(), GeodePalette.defaults());
    }

    @Override
    public void generateNoise(@NotNull WorldInfo worldInfo, @NotNull Random random,
                               int chunkX, int chunkZ, @NotNull ChunkData chunkData) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int worldX = chunkX * 16 + x;
                int worldZ = chunkZ * 16 + z;

                double[] fractal = fractalCoordsFor(worldX, worldZ);
                int escapeTime = FractalMath.mandelbrotEscapeTime(fractal[0], fractal[1]);
                int surfaceY = profile.surfaceYFor(escapeTime);

                generateColumn(chunkData, x, z, surfaceY, escapeTime);
            }
        }
    }

    /**
     * Map a world (x,z) column to its Mandelbrot-plane coordinates, with the set centered on the
     * world origin and framed/zoomed across {@code FRACTAL_WORLD_SIZE}. The
     * {@code +FRACTAL_WORLD_SIZE/2} offset re-centers {@link FractalMath#worldToFractal}'s viewport
     * (which is centered at {@code worldSize/2}) onto world {@code (0,0)}, so world origin ==
     * fractal center {@code (centerX, centerY)}. Kept verbatim from geobrot.
     *
     * @return {@code { fractalX, fractalZ }}
     */
    double[] fractalCoordsFor(int worldX, int worldZ) {
        return FractalMath.worldToFractal(
                worldX + FRACTAL_WORLD_SIZE / 2,
                worldZ + FRACTAL_WORLD_SIZE / 2,
                params.centerX(), params.centerY(), params.zoom(), FRACTAL_WORLD_SIZE);
    }

    /**
     * Pure column-material lookup for the locked vertical model: below the floor or above the
     * surface is air (void, no plinth); the bottom {@code bedrockThickness} blocks above the floor
     * are bedrock; the surface block is grass; the three blocks below that are dirt; everything
     * else down to the floor is the geode band, colored by {@link GeodePalette#geodeMaterialAt}.
     * Kept verbatim from geobrot.
     */
    Material columnMaterialAt(int y, int surfaceY, int escapeTime) {
        int floorY = profile.floorY();

        if (y < floorY || y > surfaceY) {
            return Material.AIR;
        }
        if (y < floorY + profile.bedrockThickness()) {
            return Material.BEDROCK;
        }
        if (y == surfaceY) {
            return Material.GRASS_BLOCK;
        }
        if (y >= surfaceY - 3) {
            return Material.DIRT;
        }

        int gTop = surfaceY - 4;
        int bandHeight = gTop - (floorY + profile.bedrockThickness()) + 1;
        int depthFromTop = gTop - y;
        return palette.geodeMaterialAt(escapeTime, depthFromTop, bandHeight);
    }

    /**
     * Generate a single terrain column from the floor up to this column's surface height, clamped
     * to the chunk's min/max height. Air blocks are never set (below the floor or above the
     * surface never happens here since the scan range is already floor..surface). Kept verbatim
     * from geobrot.
     */
    private void generateColumn(@NotNull ChunkData chunkData, int x, int z, int surfaceY, int escapeTime) {
        int minY = Math.max(profile.floorY(), chunkData.getMinHeight());
        int maxY = Math.min(surfaceY, chunkData.getMaxHeight() - 1);

        for (int y = minY; y <= maxY; y++) {
            Material material = columnMaterialAt(y, surfaceY, escapeTime);
            if (material != Material.AIR) {
                chunkData.setBlock(x, y, z, material);
            }
        }
    }

    @Override
    public boolean shouldGenerateNoise() {
        // MUST be false: true makes Paper run vanilla noise (a stone column) in addition to this
        // generator's blocks, leaking stone below the Y135 floor. See FlatChunkGenerator and
        // IslandSkyblockGenerator for the same fix applied there.
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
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

    /**
     * Spawn on the solid surface at the world origin (fractal center), one block above the surface
     * so the player is never inside a block. Matches the pattern used by
     * {@code IslandSkyblockGenerator#getFixedSpawnLocation} and
     * {@code FlatChunkGenerator#getFixedSpawnLocation}.
     */
    @Override
    public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
        double[] fractal = fractalCoordsFor(0, 0);
        int escapeTime = FractalMath.mandelbrotEscapeTime(fractal[0], fractal[1]);
        int surfaceY = profile.surfaceYFor(escapeTime);
        return new Location(world, 0.5, surfaceY + 1, 0.5);
    }

    @Override
    @Nullable
    public BiomeProvider getDefaultBiomeProvider(@NotNull WorldInfo worldInfo) {
        return new MandelbrotBiomeProvider();
    }
}
