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
 * Fractal mathematics utility class.
 *
 * <p>Vendored (and trimmed) from geobrot's {@code utils.FractalMath}: provides only the
 * Mandelbrot escape-time calculation, the world-to-fractal coordinate mapping, and the
 * seed-to-params hashing used to shape the MANDELBROT world type. The Julia / Burning Ship /
 * Tricorn variants and the fractal-type normalizer are out of scope for this generator and were
 * dropped.
 */
public class FractalMath {

    /**
     * Maximum iterations for fractal calculation
     */
    private static final int MAX_ITERATIONS = 100;

    /**
     * Escape radius squared (optimization to avoid sqrt)
     */
    private static final double ESCAPE_RADIUS_SQUARED = 4.0;

    private FractalMath() {
    }

    /**
     * Calculate the Mandelbrot set escape-time for a given complex number
     *
     * @param x Real part of complex number
     * @param y Imaginary part of complex number
     * @return Escape-time value (0 to MAX_ITERATIONS)
     */
    public static int mandelbrotEscapeTime(double x, double y) {
        double zx = 0.0;
        double zy = 0.0;
        int iteration = 0;

        while (iteration < MAX_ITERATIONS) {
            // Calculate z^2 + c
            double zx2 = zx * zx;
            double zy2 = zy * zy;

            // Check if we've escaped
            if (zx2 + zy2 > ESCAPE_RADIUS_SQUARED) {
                break;
            }

            // z = z^2 + c
            zy = 2.0 * zx * zy + y;
            zx = zx2 - zy2 + x;

            iteration++;
        }

        return iteration;
    }

    /**
     * Map world coordinates to fractal coordinates
     *
     * @param worldX World X coordinate
     * @param worldZ World Z coordinate
     * @param centerX Fractal center X
     * @param centerY Fractal center Y
     * @param zoom Zoom level (higher = more zoomed in)
     * @param worldSize Size of the world area
     * @return Array with [fractalX, fractalY]
     */
    public static double[] worldToFractal(int worldX, int worldZ, double centerX, double centerY,
                                         double zoom, int worldSize) {
        // Normalize world coordinates to [-1, 1] range
        double normalizedX = (worldX - worldSize / 2.0) / (worldSize / 2.0);
        double normalizedZ = (worldZ - worldSize / 2.0) / (worldSize / 2.0);

        // Apply zoom and center
        double fractalX = normalizedX / zoom + centerX;
        double fractalY = normalizedZ / zoom + centerY;

        return new double[]{fractalX, fractalY};
    }

    /**
     * Generate a fractal seed from a string
     *
     * @param seedString String to convert to fractal parameters
     * @return Array with [centerX, centerY, zoom]
     */
    public static double[] seedToFractalParams(String seedString) {
        if (seedString == null || seedString.isEmpty()) {
            // Default interesting location
            return new double[]{-0.7, 0.0, 1.0};
        }

        // Use string hash to generate consistent parameters
        int hash = seedString.hashCode();

        // Generate center coordinates (interesting region of Mandelbrot set)
        double centerX = -2.0 + (hash & 0x7FFF) / 32767.0 * 3.0; // Range: -2.0 to 1.0
        double centerY = -1.5 + ((hash >> 16) & 0x7FFF) / 32767.0 * 3.0; // Range: -1.5 to 1.5

        // Generate zoom level
        double zoom = 0.5 + (Math.abs(hash) % 1000) / 1000.0 * 2.0; // Range: 0.5 to 2.5

        return new double[]{centerX, centerY, zoom};
    }

    /**
     * Get the maximum iteration count
     *
     * @return Maximum iterations
     */
    public static int getMaxIterations() {
        return MAX_ITERATIONS;
    }
}
