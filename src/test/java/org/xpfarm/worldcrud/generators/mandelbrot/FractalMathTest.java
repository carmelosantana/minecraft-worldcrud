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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link FractalMath}: the vendored Mandelbrot escape-time, world-to-fractal
 * mapping, and seed-to-params hashing used by the MANDELBROT world type.
 */
class FractalMathTest {

    private static final double EPSILON = 1e-10;

    // ---- mandelbrotEscapeTime -------------------------------------------------------------

    @Test
    void interiorPointNeverEscapesAndHitsMaxIterations() {
        assertEquals(FractalMath.getMaxIterations(), FractalMath.mandelbrotEscapeTime(0.0, 0.0),
                "Origin is in the Mandelbrot set");
        assertEquals(FractalMath.getMaxIterations(), FractalMath.mandelbrotEscapeTime(-1.0, 0.0),
                "(-1, 0) is in the Mandelbrot set");
    }

    @Test
    void pointWellOutsideTheSetEscapesQuickly() {
        int iterations = FractalMath.mandelbrotEscapeTime(2.0, 0.0);
        assertTrue(iterations < FractalMath.getMaxIterations(), "(2, 0) should escape");
        assertTrue(iterations > 0, "(2, 0) should escape after at least one iteration");

        iterations = FractalMath.mandelbrotEscapeTime(1000.0, 1000.0);
        assertEquals(1, iterations, "Very large coordinates should escape immediately");
    }

    // ---- worldToFractal --------------------------------------------------------------------

    @Test
    void worldToFractalMapsCenterAndEdgesOfTheWorld() {
        double[] center = FractalMath.worldToFractal(500, 500, 0.0, 0.0, 1.0, 1000);
        assertEquals(0.0, center[0], EPSILON);
        assertEquals(0.0, center[1], EPSILON);

        double[] farEdge = FractalMath.worldToFractal(1000, 1000, 0.0, 0.0, 1.0, 1000);
        assertEquals(1.0, farEdge[0], EPSILON);
        assertEquals(1.0, farEdge[1], EPSILON);

        double[] nearEdge = FractalMath.worldToFractal(0, 0, 0.0, 0.0, 1.0, 1000);
        assertEquals(-1.0, nearEdge[0], EPSILON);
        assertEquals(-1.0, nearEdge[1], EPSILON);
    }

    @Test
    void worldToFractalAppliesCenterOffsetAndZoom() {
        double[] offset = FractalMath.worldToFractal(500, 500, -0.5, 0.5, 1.0, 1000);
        assertEquals(-0.5, offset[0], EPSILON);
        assertEquals(0.5, offset[1], EPSILON);

        double[] zoomed = FractalMath.worldToFractal(1000, 1000, 0.0, 0.0, 2.0, 1000);
        assertEquals(0.5, zoomed[0], EPSILON);
        assertEquals(0.5, zoomed[1], EPSILON);
    }

    // ---- seedToFractalParams: determinism ----------------------------------------------------

    @Test
    void seedToFractalParamsIsDeterministicForTheSameSeed() {
        double[] first = FractalMath.seedToFractalParams("same-seed");
        double[] second = FractalMath.seedToFractalParams("same-seed");

        assertEquals(first[0], second[0], EPSILON);
        assertEquals(first[1], second[1], EPSILON);
        assertEquals(first[2], second[2], EPSILON);
    }

    @Test
    void seedToFractalParamsGenerallyDiffersAcrossSeeds() {
        double[] a = FractalMath.seedToFractalParams("mandelbrot-pin-1");
        double[] b = FractalMath.seedToFractalParams("mandelbrot-pin-2");

        assertFalse(a[0] == b[0] && a[1] == b[1] && a[2] == b[2],
                "Different seeds should generally produce different triples");
    }

    // ---- seedToFractalParams: pinned stability ------------------------------------------------

    @Test
    void seedToFractalParamsIsPinnedForKnownSeeds() {
        double[] pin1 = FractalMath.seedToFractalParams("mandelbrot-pin-1");
        assertEquals(-0.041261024811548364, pin1[0], EPSILON);
        assertEquals(-1.2658925138096255, pin1[1], EPSILON);
        assertEquals(2.392, pin1[2], EPSILON);

        double[] pin2 = FractalMath.seedToFractalParams("mandelbrot-pin-2");
        assertEquals(-0.041169469283120375, pin2[0], EPSILON);
        assertEquals(-1.2658925138096255, pin2[1], EPSILON);
        assertEquals(2.394, pin2[2], EPSILON);
    }

    @Test
    void seedToFractalParamsOnBlankOrNullReturnsTheDefaultLocation() {
        double[] blank = FractalMath.seedToFractalParams("");
        assertEquals(-0.7, blank[0], EPSILON);
        assertEquals(0.0, blank[1], EPSILON);
        assertEquals(1.0, blank[2], EPSILON);

        double[] nullSeed = FractalMath.seedToFractalParams(null);
        assertEquals(-0.7, nullSeed[0], EPSILON);
        assertEquals(0.0, nullSeed[1], EPSILON);
        assertEquals(1.0, nullSeed[2], EPSILON);
    }
}
