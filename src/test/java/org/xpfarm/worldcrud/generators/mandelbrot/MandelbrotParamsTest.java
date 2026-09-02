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

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link MandelbrotParams#forParam(String)}: resolving a {@code /mandel create}
 * argument to fractal parameters, either from a hardcoded preset name or by falling back to the
 * seed-hashing behavior in {@link FractalMath#seedToFractalParams(String)}.
 */
class MandelbrotParamsTest {

    private static final double DELTA = 1e-9;

    @Test
    void classicPresetResolvesToItsExactTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("classic");

        assertEquals(-0.7, params.centerX(), DELTA);
        assertEquals(0.0, params.centerY(), DELTA);
        assertEquals(1.0, params.zoom(), DELTA);
    }

    @Test
    void spiralPresetResolvesToItsExactTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("spiral");

        assertEquals(-0.16, params.centerX(), DELTA);
        assertEquals(1.038, params.centerY(), DELTA);
        assertEquals(0.8, params.zoom(), DELTA);
    }

    @Test
    void seahorsePresetResolvesToItsExactTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("seahorse");

        assertEquals(-0.74529, params.centerX(), DELTA);
        assertEquals(0.11307, params.centerY(), DELTA);
        assertEquals(1.5, params.zoom(), DELTA);
    }

    @Test
    void elephantPresetResolvesToItsExactTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("elephant");

        assertEquals(0.25, params.centerX(), DELTA);
        assertEquals(0.0, params.centerY(), DELTA);
        assertEquals(1.2, params.zoom(), DELTA);
    }

    @Test
    void presetMatchingIsCaseInsensitive() {
        MandelbrotParams upper = MandelbrotParams.forParam("SPIRAL");
        MandelbrotParams mixed = MandelbrotParams.forParam("Spiral");
        MandelbrotParams lower = MandelbrotParams.forParam("spiral");

        for (MandelbrotParams params : new MandelbrotParams[]{upper, mixed, lower}) {
            assertEquals(-0.16, params.centerX(), DELTA);
            assertEquals(1.038, params.centerY(), DELTA);
            assertEquals(0.8, params.zoom(), DELTA);
        }
    }

    @Test
    void nonPresetStringRoutesThroughSeedToFractalParamsAndIsDeterministic() {
        MandelbrotParams first = MandelbrotParams.forParam("somerandomseed");
        MandelbrotParams second = MandelbrotParams.forParam("somerandomseed");

        double[] expected = FractalMath.seedToFractalParams("somerandomseed");
        assertEquals(expected[0], first.centerX(), DELTA);
        assertEquals(expected[1], first.centerY(), DELTA);
        assertEquals(expected[2], first.zoom(), DELTA);

        assertEquals(first.centerX(), second.centerX(), DELTA);
        assertEquals(first.centerY(), second.centerY(), DELTA);
        assertEquals(first.zoom(), second.zoom(), DELTA);
    }

    @Test
    void blankResolvesToClassicsTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("");

        assertEquals(-0.7, params.centerX(), DELTA);
        assertEquals(0.0, params.centerY(), DELTA);
        assertEquals(1.0, params.zoom(), DELTA);
    }

    @Test
    void nullResolvesToClassicsTriple() {
        MandelbrotParams params = MandelbrotParams.forParam(null);

        assertEquals(-0.7, params.centerX(), DELTA);
        assertEquals(0.0, params.centerY(), DELTA);
        assertEquals(1.0, params.zoom(), DELTA);
    }

    @Test
    void blankWithOnlyWhitespaceResolvesToClassicsTriple() {
        MandelbrotParams params = MandelbrotParams.forParam("   ");

        assertEquals(-0.7, params.centerX(), DELTA);
        assertEquals(0.0, params.centerY(), DELTA);
        assertEquals(1.0, params.zoom(), DELTA);
    }
}
