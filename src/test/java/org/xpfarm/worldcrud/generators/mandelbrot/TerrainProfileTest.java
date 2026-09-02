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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link TerrainProfile}: the immutable holder of the locked terrain numbers
 * (floor/surface/relief/iterations/bedrock) for the MANDELBROT world type.
 */
class TerrainProfileTest {

    @Test
    void defaultProfileHasTheLockedTerrainNumbers() {
        TerrainProfile profile = TerrainProfile.defaultProfile();

        assertEquals(135, profile.floorY(), "floor is Y135");
        assertEquals(153, profile.surfaceBaseY());
        assertEquals(12, profile.reliefAmplitude());
        assertEquals(FractalMath.getMaxIterations(), profile.maxIterations());
        assertEquals(2, profile.bedrockThickness());
    }

    @Test
    void surfaceYForZeroEscapeTimeIsFloorish() {
        TerrainProfile profile = TerrainProfile.defaultProfile();

        assertEquals(153, profile.surfaceYFor(0));
    }

    @Test
    void surfaceYForMaxEscapeTimeIsApproximatelyY165() {
        TerrainProfile profile = TerrainProfile.defaultProfile();

        assertEquals(165, profile.surfaceYFor(FractalMath.getMaxIterations()));
    }

    @Test
    void surfaceYForIsMonotonicAcrossEscapeTime() {
        TerrainProfile profile = TerrainProfile.defaultProfile();

        int previous = profile.surfaceYFor(0);
        for (int escape = 1; escape <= FractalMath.getMaxIterations(); escape++) {
            int current = profile.surfaceYFor(escape);
            assertTrue(current >= previous,
                    "surfaceYFor must be non-decreasing in escape time (escape=" + escape + ")");
            previous = current;
        }
    }

    @Test
    void maxSurfaceYEqualsTheValueAtMaxIterations() {
        TerrainProfile profile = TerrainProfile.defaultProfile();

        assertEquals(profile.surfaceYFor(FractalMath.getMaxIterations()), profile.maxSurfaceY());
        assertEquals(165, profile.maxSurfaceY());
    }
}
