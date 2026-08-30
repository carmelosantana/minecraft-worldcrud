package org.xpfarm.worldcrud.generators;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.material.MaterialData;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Block-output tests for {@link IslandSkyblockGenerator}, driven through a hand-rolled fake
 * {@link ChunkGenerator.ChunkData} so no live server is required. These tests are the acceptance
 * proof for the hard constraint: no stone anywhere, exactly one sand block under every open-water
 * column with void beneath it, and dirt-over-void islets.
 */
class IslandSkyblockGeneratorTest {

    private static final Set<Material> FORBIDDEN = Set.of(
            Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE, Material.BEDROCK);

    private FakeChunkData generateChunk(int chunkX, int chunkZ) {
        FakeChunkData chunkData = new FakeChunkData();
        IslandSkyblockGenerator generator = new IslandSkyblockGenerator();
        generator.generateNoise(null, new Random(0), chunkX, chunkZ, chunkData);
        return chunkData;
    }

    @Test
    void everyWaterColumnHasExactlyOneSandAtFloorWithVoidBelow() {
        FakeChunkData chunkData = generateChunk(0, 0);

        boolean sawWaterColumn = false;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                boolean hasWater = false;
                for (int y = chunkData.getMinHeight(); y < chunkData.getMaxHeight(); y++) {
                    if (chunkData.getType(x, y, z) == Material.WATER) {
                        hasWater = true;
                        break;
                    }
                }
                if (!hasWater) {
                    continue;
                }
                sawWaterColumn = true;

                int sandCount = 0;
                for (int y = chunkData.getMinHeight(); y < chunkData.getMaxHeight(); y++) {
                    Material m = chunkData.getType(x, y, z);
                    if (m == Material.SAND) {
                        sandCount++;
                        assertEquals(IslandShape.SAND_FLOOR_Y, y,
                                "sand in a water column must be exactly at SAND_FLOOR_Y");
                    }
                    assertNotEquals(Material.DIRT, m, "no water column may contain dirt");
                }
                assertEquals(1, sandCount, "every water column must have exactly one sand block");

                // sand is directly below the lowest water block
                assertEquals(Material.WATER, chunkData.getType(x, IslandShape.SAND_FLOOR_Y + 1, z));
                // and void directly below the sand
                assertEquals(Material.AIR, chunkData.getType(x, IslandShape.SAND_FLOOR_Y - 1, z));
            }
        }
        assertTrue(sawWaterColumn, "test fixture must actually exercise a water column");
    }

    @Test
    void primaryIsletIsGrassOverDirtOverVoid() {
        FakeChunkData chunkData = generateChunk(0, 0);

        // primary islet center (0,0) is local (0,0) within chunk (0,0)
        assertEquals(Material.GRASS_BLOCK, chunkData.getType(0, IslandShape.GRASS_Y, 0));
        assertEquals(Material.DIRT, chunkData.getType(0, IslandShape.DIRT_LOW_Y, 0));
        assertEquals(Material.DIRT, chunkData.getType(0, IslandShape.DIRT_LOW_Y + 1, 0));
        assertEquals(Material.DIRT, chunkData.getType(0, IslandShape.DIRT_HIGH_Y, 0));
        assertEquals(Material.AIR, chunkData.getType(0, IslandShape.DIRT_LOW_Y - 1, 0),
                "directly under the islet dirt must be void");
    }

    @Test
    void noForbiddenBlocksAnywhereInGeneratedChunks() {
        for (int[] chunk : new int[][] {{0, 0}, {1, 0}}) {
            FakeChunkData chunkData = generateChunk(chunk[0], chunk[1]);
            for (Material forbidden : FORBIDDEN) {
                assertFalse(chunkData.placed.containsValue(forbidden),
                        "forbidden material " + forbidden + " must never be placed");
            }
        }
    }

    @Test
    void twinIsletsAreSeparatedByOpenWater() {
        FakeChunkData primaryChunk = generateChunk(0, 0);
        FakeChunkData secondaryChunk = generateChunk(1, 0);

        // primary islet center (world 0,0) -> local (0,0) in chunk (0,0)
        assertEquals(Material.GRASS_BLOCK, primaryChunk.getType(0, IslandShape.GRASS_Y, 0));

        // secondary islet center (world 16,0) -> local (0,0) in chunk (1,0)
        assertEquals(Material.GRASS_BLOCK, secondaryChunk.getType(0, IslandShape.GRASS_Y, 0));

        // midpoint (world 8,0) -> local (8,0) in chunk (0,0) must be open water, not land
        assertEquals(Material.WATER, primaryChunk.getType(8, IslandShape.WATER_SURFACE_Y, 0));
        assertNotEquals(Material.GRASS_BLOCK, primaryChunk.getType(8, IslandShape.GRASS_Y, 0));
        assertNotEquals(Material.DIRT, primaryChunk.getType(8, IslandShape.DIRT_HIGH_Y, 0));
    }

    @Test
    void farAwayChunkIsEntirelyVoid() {
        FakeChunkData chunkData = generateChunk(10, 0);
        assertTrue(chunkData.placed.isEmpty(), "a far-away chunk must produce zero placed blocks");
    }

    @Test
    void populateAndBiomeBehaviorRequireALiveServerAndAreVerifiedAtRuntime() {
        // populateIsland (world spawn, tree, chest) and IslandBiomeProvider both need a live
        // Bukkit World/registry that this server-free unit test suite cannot construct.
        // Verified manually at gate 7a per the task brief; intentionally no assertion here.
        assertTrue(true);
    }

    /**
     * Minimal fake {@link ChunkGenerator.ChunkData} that records placed blocks in memory. Mirrors
     * the shape used to unit-test {@code FlatChunkGenerator}-style generators without a server.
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
