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

/**
 * Immutable {@code (centerX, centerY, zoom)} triple that positions and scales the Mandelbrot
 * fractal window a MANDELBROT world is generated from.
 *
 * <p>{@link #forParam(String)} is the in-tree replacement for geobrot's config-driven
 * {@code FractalWorldManager.resolveFractalParams}: it resolves a {@code /mandel create}
 * argument against a small hardcoded preset table, falling back to
 * {@link FractalMath#seedToFractalParams(String)} for any other free-form seed. WorldCRUD has no
 * config surface for this generator, so the preset values below are locked, not configurable.
 */
public final class MandelbrotParams {

    private static final MandelbrotParams CLASSIC = new MandelbrotParams(-0.7, 0.0, 1.0);

    private final double centerX;
    private final double centerY;
    private final double zoom;

    private MandelbrotParams(double centerX, double centerY, double zoom) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.zoom = zoom;
    }

    public double centerX() {
        return centerX;
    }

    public double centerY() {
        return centerY;
    }

    public double zoom() {
        return zoom;
    }

    /**
     * Resolve a {@code /mandel create} argument to fractal parameters.
     *
     * <p>Matches {@code param} case-insensitively against the locked preset table
     * ({@code classic}, {@code spiral}, {@code seahorse}, {@code elephant}); any other non-blank
     * value is treated as a free seed and routed through
     * {@link FractalMath#seedToFractalParams(String)}. A blank or {@code null} argument resolves
     * to the {@code classic} preset.
     */
    public static MandelbrotParams forParam(String param) {
        if (param == null || param.isBlank()) {
            return CLASSIC;
        }

        String normalized = param.trim().toLowerCase();
        switch (normalized) {
            case "classic":
                return CLASSIC;
            case "spiral":
                return new MandelbrotParams(-0.16, 1.038, 0.8);
            case "seahorse":
                return new MandelbrotParams(-0.74529, 0.11307, 1.5);
            case "elephant":
                return new MandelbrotParams(0.25, 0.0, 1.2);
            default:
                double[] seeded = FractalMath.seedToFractalParams(param);
                return new MandelbrotParams(seeded[0], seeded[1], seeded[2]);
        }
    }
}
