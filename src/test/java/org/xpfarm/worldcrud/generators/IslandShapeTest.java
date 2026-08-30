package org.xpfarm.worldcrud.generators;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IslandShapeTest {

    @Test
    void primaryCenterIsPrimaryLand() {
        assertEquals(IslandShape.ColumnType.PRIMARY_LAND, IslandShape.classify(0, 0));
    }

    @Test
    void pointNearPrimaryRadiusIsPrimaryLand() {
        // distance ~3 from primary center (0,0) -> within land radius 4.0
        assertEquals(IslandShape.ColumnType.PRIMARY_LAND, IslandShape.classify(3, 0));
    }

    @Test
    void secondaryCenterIsSecondaryLand() {
        assertEquals(IslandShape.ColumnType.SECONDARY_LAND, IslandShape.classify(16, 0));
    }

    @Test
    void midpointBetweenIsletsIsWater() {
        // (8,0) is midway between (0,0) and (16,0) -- proves twin islets share one lagoon
        assertEquals(IslandShape.ColumnType.WATER, IslandShape.classify(8, 0));
    }

    @Test
    void justOutsidePrimaryLandRadiusIsBeach() {
        // primary land radius is 4.0, beach band is 4.0 < dist <= 5.5
        assertEquals(IslandShape.ColumnType.BEACH, IslandShape.classify(5, 0));
    }

    @Test
    void justOutsideSecondaryLandRadiusIsBeach() {
        // secondary land radius is 3.0, beach band is 3.0 < dist <= 4.5; (20,0) is dist=4.0 from (16,0)
        assertEquals(IslandShape.ColumnType.BEACH, IslandShape.classify(20, 0));
    }

    @Test
    void openLagoonPointIsWater() {
        assertEquals(IslandShape.ColumnType.WATER, IslandShape.classify(8, 6));
    }

    @Test
    void pointFarOutsideCapsuleIsVoid() {
        assertEquals(IslandShape.ColumnType.VOID, IslandShape.classify(0, 40));
    }

    @Test
    void heightConstantsAreExact() {
        assertEquals(96, IslandShape.SAND_FLOOR_Y);
        assertEquals(100, IslandShape.WATER_SURFACE_Y);
        assertEquals(101, IslandShape.GRASS_Y);
        assertEquals(102, IslandShape.SPAWN_Y);
    }

    @Test
    void spawnAnchorConstantsAreExact() {
        assertEquals(0, IslandShape.PRIMARY_CENTER_X);
        assertEquals(0, IslandShape.PRIMARY_CENTER_Z);
    }

    @Test
    void pointInWallBandClassifiesWall() {
        // (8,8): capsuleDist from (8,8) to segment (0,0)-(16,0) is 8.0 -- just outside the water
        // radius (7.0) on the capsule's flank, inside the wall band (7.0 < d <= 8.0).
        assertEquals(IslandShape.ColumnType.WALL, IslandShape.classify(8, 8));
    }

    @Test
    void pointBeyondWallHalfIsVoid() {
        // (8,9): capsuleDist is 9.0, beyond WALL_HALF (8.0).
        assertEquals(IslandShape.ColumnType.VOID, IslandShape.classify(8, 9));
    }

    @Test
    void capsuleCenterIsStillWaterAndIsletsAreStillLandAcrossIt() {
        assertEquals(IslandShape.ColumnType.WATER, IslandShape.classify(8, 0));
        assertEquals(IslandShape.ColumnType.PRIMARY_LAND, IslandShape.classify(0, 0));
        assertEquals(IslandShape.ColumnType.SECONDARY_LAND, IslandShape.classify(16, 0));
    }
}
