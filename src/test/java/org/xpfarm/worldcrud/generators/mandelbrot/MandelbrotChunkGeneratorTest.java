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

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.material.MaterialData;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Block-output and flag-lock tests for {@link MandelbrotChunkGenerator}, driven through a
 * hand-rolled fake {@link ChunkGenerator.ChunkData} so no live server is required. Mirrors the
 * {@code FakeChunkData} pattern used to unit-test {@code IslandSkyblockGenerator}.
 */
class MandelbrotChunkGeneratorTest {

    private FakeChunkData generateChunk(MandelbrotChunkGenerator generator, int chunkX, int chunkZ) {
        FakeChunkData chunkData = new FakeChunkData();
        generator.generateNoise(null, new Random(0), chunkX, chunkZ, chunkData);
        return chunkData;
    }

    @Test
    void generatorDisablesVanillaNoiseAndExtraPassesButAllowsMobs() {
        MandelbrotChunkGenerator g = MandelbrotChunkGenerator.forParam(null);

        assertFalse(g.shouldGenerateNoise(), "THE regression lock -- true re-leaks vanilla stone");
        assertFalse(g.shouldGenerateSurface());
        assertFalse(g.shouldGenerateCaves());
        assertFalse(g.shouldGenerateDecorations());
        assertFalse(g.shouldGenerateStructures());
        assertTrue(g.shouldGenerateMobs());
    }

    @Test
    void classicOriginColumnIsGrassOverDirtOverGeodeOverBedrockOverVoid() {
        MandelbrotChunkGenerator generator = MandelbrotChunkGenerator.forParam(null);
        FakeChunkData chunkData = generateChunk(generator, 0, 0);

        // world (0,0) is the fractal center for the classic preset (-0.7, 0) which is in-set
        // (escape time == 100 == maxIterations), so surfaceYFor(100) == 165.
        assertEquals(Material.GRASS_BLOCK, chunkData.getType(0, 165, 0));

        assertEquals(Material.DIRT, chunkData.getType(0, 164, 0));
        assertEquals(Material.DIRT, chunkData.getType(0, 163, 0));
        assertEquals(Material.DIRT, chunkData.getType(0, 162, 0));

        // geode band: some non-AIR material from the palette, strictly between the dirt and bedrock
        Material geode = chunkData.getType(0, 140, 0);
        assertNotEquals(Material.AIR, geode);
        assertNotEquals(Material.DIRT, geode);
        assertNotEquals(Material.GRASS_BLOCK, geode);
        assertNotEquals(Material.BEDROCK, geode);

        // bedrock: bottom bedrockThickness (2) blocks above the floor (135)
        assertEquals(Material.BEDROCK, chunkData.getType(0, 135, 0));
        assertEquals(Material.BEDROCK, chunkData.getType(0, 136, 0));

        // void: below the floor and above the surface
        assertEquals(Material.AIR, chunkData.getType(0, 134, 0), "below the floor must be void");
        assertEquals(Material.AIR, chunkData.getType(0, 166, 0), "above the surface must be void");
    }

    @Test
    void fractalCoordsForCentersWorldOriginOnParamsCenter() {
        MandelbrotChunkGenerator generator = MandelbrotChunkGenerator.forParam(null);

        double[] fractal = generator.fractalCoordsFor(0, 0);

        assertEquals(-0.7, fractal[0], 1e-9, "world origin must map to classic centerX");
        assertEquals(0.0, fractal[1], 1e-9, "world origin must map to classic centerY");
    }

    @Test
    void columnResolutionIsDeterministicAcrossCalls() {
        MandelbrotChunkGenerator generator = MandelbrotChunkGenerator.forParam(null);

        FakeChunkData first = generateChunk(generator, 0, 0);
        FakeChunkData second = generateChunk(generator, 0, 0);

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 130; y <= 170; y++) {
                    assertEquals(first.getType(x, y, z), second.getType(x, y, z),
                            "column resolution must be pure/deterministic");
                }
            }
        }
    }

    @Test
    void bareGeneratorResolvesToClassicPresetNotGeobrotOriginDefault() {
        // The critical correctness trap: a bare/no-arg generator must be classic (-0.7, 0, 1.0),
        // NOT geobrot's no-arg default (0.0, 0.0, 1.0).
        MandelbrotChunkGenerator bare = new MandelbrotChunkGenerator();

        double[] fractal = bare.fractalCoordsFor(0, 0);

        assertEquals(-0.7, fractal[0], 1e-9);
        assertEquals(0.0, fractal[1], 1e-9);
    }

    @Test
    void forParamWithPresetNameResolvesDifferentCenter() {
        MandelbrotChunkGenerator elephant = MandelbrotChunkGenerator.forParam("elephant");

        double[] fractal = elephant.fractalCoordsFor(0, 0);

        assertEquals(0.25, fractal[0], 1e-9);
        assertEquals(0.0, fractal[1], 1e-9);
    }

    /**
     * Minimal fake {@link ChunkGenerator.ChunkData} that records placed blocks in memory. Mirrors
     * the shape used to unit-test {@code IslandSkyblockGenerator}.
     */
    private static final class FakeChunkData implements ChunkGenerator.ChunkData {
        private final Map<Long, Material> placed = new HashMap<>();

        private static long key(int x, int y, int z) {
            return (((long) x & 0xFFFF) << 40) | (((long) y & 0xFFFFFF) << 16) | ((long) z & 0xFFFF);
        }

        @Override
        public int getMinHeight() {
            return -64;
        }

        @Override
        public int getMaxHeight() {
            return 320;
        }

        @Override
        public org.bukkit.block.Biome getBiome(int x, int y, int z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setBlock(int x, int y, int z, Material material) {
            placed.put(key(x, y, z), material);
        }

        @Override
        public void setBlock(int x, int y, int z, MaterialData material) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setBlock(int x, int y, int z, BlockData blockData) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, Material material) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, MaterialData material) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, BlockData blockData) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Material getType(int x, int y, int z) {
            return placed.getOrDefault(key(x, y, z), Material.AIR);
        }

        @Override
        public MaterialData getTypeAndData(int x, int y, int z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public BlockData getBlockData(int x, int y, int z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public byte getData(int x, int y, int z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int getHeight(org.bukkit.HeightMap heightMap, int x, int z) {
            throw new UnsupportedOperationException();
        }
    }
}
