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

/**
 * Pure, server-free geometric classifier for the {@code SKYBLOCK_ISLAND} world type: a twin-islet
 * aquatic lagoon shared by a primary and secondary landmass.
 *
 * <p>This is the single source of geometric truth. Both {@link IslandSkyblockGenerator} (block
 * placement) and {@link IslandBiomeProvider} (biome selection) call {@link #classify(int, int)} so
 * the two can never disagree about where land, beach, water, and void fall. No Bukkit types are
 * referenced here beyond what is unavoidable — in fact none at all, so this class loads and runs
 * with zero server dependency and is fully unit-testable off a live server.
 */
public final class IslandShape {

    private IslandShape() {
    }

    /** The classification of a single (x, z) world column. */
    public enum ColumnType {
        PRIMARY_LAND,
        SECONDARY_LAND,
        BEACH,
        WATER,
        WALL,
        VOID
    }

    // --- Height constants (Y levels) ---------------------------------------------------------

    /**
     * The single sand block under every open-water column; below it is void. Also the bottom of
     * the full-height sand column used by {@link ColumnType#BEACH} and {@link ColumnType#WALL}
     * (the shore and the lagoon's retaining ring share this floor).
     */
    public static final int SAND_FLOOR_Y = 96;

    /**
     * Water occupies Y = 97..100 (four blocks deep); this is also the top of the full-height sand
     * column used by {@link ColumnType#BEACH} and {@link ColumnType#WALL}, so the beach/wall sand
     * surface matches the water surface exactly.
     */
    public static final int WATER_SURFACE_Y = 100;

    /** Dirt body of the islets: Y = 98, 99, 100 (grass cap sits at {@link #GRASS_Y}). */
    public static final int DIRT_LOW_Y = 98;
    public static final int DIRT_HIGH_Y = 100;

    /** Grass cap on islets, and top of the beach/water surface sand. */
    public static final int GRASS_Y = 101;

    /** One block above the grass cap at the primary islet center — the fixed spawn height. */
    public static final int SPAWN_Y = 102;

    // --- Footprint (world X/Z) ----------------------------------------------------------------

    public static final double PRIMARY_CENTER_X = 0.0;
    public static final double PRIMARY_CENTER_Z = 0.0;
    public static final double PRIMARY_LAND_RADIUS = 4.0;
    public static final double PRIMARY_BEACH_RADIUS = 5.5;

    public static final double SECONDARY_CENTER_X = 16.0;
    public static final double SECONDARY_CENTER_Z = 0.0;
    public static final double SECONDARY_LAND_RADIUS = 3.0;
    public static final double SECONDARY_BEACH_RADIUS = 4.5;

    /** Lagoon capsule: distance from (x,z) to the segment (0,0)-(16,0). */
    public static final double LAGOON_SEGMENT_X0 = 0.0;
    public static final double LAGOON_SEGMENT_X1 = 16.0;

    /** Open water fills the capsule out to this radius (shrunk from 8.0 to make room for WALL). */
    public static final double WATER_HALF = 7.0;

    /**
     * The sand retaining wall rings the capsule from {@link #WATER_HALF} out to this radius,
     * sealing every open-water face against the void beyond.
     */
    public static final double WALL_HALF = 8.0;

    /**
     * Classifies a world column by precedence: land (primary or secondary) &gt; beach &gt; water
     * (inside {@link #WATER_HALF} of the lagoon capsule) &gt; wall (the sealing ring out to
     * {@link #WALL_HALF}) &gt; void.
     */
    public static ColumnType classify(int worldX, int worldZ) {
        double x = worldX;
        double z = worldZ;

        double primaryDist = distance(x, z, PRIMARY_CENTER_X, PRIMARY_CENTER_Z);
        if (primaryDist <= PRIMARY_LAND_RADIUS) {
            return ColumnType.PRIMARY_LAND;
        }

        double secondaryDist = distance(x, z, SECONDARY_CENTER_X, SECONDARY_CENTER_Z);
        if (secondaryDist <= SECONDARY_LAND_RADIUS) {
            return ColumnType.SECONDARY_LAND;
        }

        if (primaryDist <= PRIMARY_BEACH_RADIUS || secondaryDist <= SECONDARY_BEACH_RADIUS) {
            return ColumnType.BEACH;
        }

        double capsuleDist = segmentDistance(x, z);
        if (capsuleDist <= WATER_HALF) {
            return ColumnType.WATER;
        }

        if (capsuleDist <= WALL_HALF) {
            return ColumnType.WALL;
        }

        return ColumnType.VOID;
    }

    private static double distance(double x, double z, double cx, double cz) {
        double dx = x - cx;
        double dz = z - cz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double segmentDistance(double x, double z) {
        double cx = Math.max(LAGOON_SEGMENT_X0, Math.min(x, LAGOON_SEGMENT_X1));
        double dx = x - cx;
        return Math.sqrt(dx * dx + z * z);
    }
}
