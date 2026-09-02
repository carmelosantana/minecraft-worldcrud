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
 * Immutable holder of the locked terrain shape numbers used by the MANDELBROT generator: the
 * floor and surface heights, the amount of relief the escape-time gradient carves into the
 * surface, the iteration ceiling the relief is normalized against, and the bedrock thickness
 * above the floor.
 *
 * <p>Vendored from geobrot's {@code worlds.TerrainProfile} with the {@code fromConfig} parsing
 * dropped - WorldCRUD has no config surface for this generator, so only the locked
 * {@link #defaultProfile()} exists.
 */
public final class TerrainProfile {

    private static final int DEFAULT_FLOOR_Y = 135;
    private static final int DEFAULT_SURFACE_BASE_Y = 153;
    private static final int DEFAULT_RELIEF_AMPLITUDE = 12;
    private static final int DEFAULT_BEDROCK_THICKNESS = 2;

    private final int floorY;
    private final int surfaceBaseY;
    private final int reliefAmplitude;
    private final int maxIterations;
    private final int bedrockThickness;

    /**
     * Create a terrain profile from explicit values.
     *
     * @param floorY the lowest Y the generator ever places solid terrain at
     * @param surfaceBaseY the surface height at escape-time 0
     * @param reliefAmplitude the maximum number of blocks the escape-time gradient adds on
     *                        top of {@code surfaceBaseY}
     * @param maxIterations the escape-time ceiling {@code surfaceYFor} normalizes against
     * @param bedrockThickness the bedrock layer thickness immediately above {@code floorY}
     */
    public TerrainProfile(int floorY, int surfaceBaseY, int reliefAmplitude, int maxIterations,
            int bedrockThickness) {
        this.floorY = floorY;
        this.surfaceBaseY = surfaceBaseY;
        this.reliefAmplitude = reliefAmplitude;
        this.maxIterations = maxIterations;
        this.bedrockThickness = bedrockThickness;
    }

    /**
     * The locked default profile: floorY 135, surfaceBaseY 153, reliefAmplitude 12,
     * maxIterations from {@link FractalMath#getMaxIterations()}, bedrockThickness 2.
     */
    public static TerrainProfile defaultProfile() {
        return new TerrainProfile(DEFAULT_FLOOR_Y, DEFAULT_SURFACE_BASE_Y,
                DEFAULT_RELIEF_AMPLITUDE, FractalMath.getMaxIterations(),
                DEFAULT_BEDROCK_THICKNESS);
    }

    public int floorY() {
        return floorY;
    }

    public int surfaceBaseY() {
        return surfaceBaseY;
    }

    public int reliefAmplitude() {
        return reliefAmplitude;
    }

    public int maxIterations() {
        return maxIterations;
    }

    public int bedrockThickness() {
        return bedrockThickness;
    }

    /**
     * The surface Y for a given escape-time: {@code surfaceBaseY} plus a share of
     * {@code reliefAmplitude} proportional to how close the point is to {@code maxIterations}.
     */
    public int surfaceYFor(int escapeTime) {
        return surfaceBaseY + (int) Math.round(reliefAmplitude * escapeTime / (double) maxIterations);
    }

    /**
     * The highest surface Y this profile can ever produce (at escape-time == maxIterations).
     * Used as the spawn-fallback ceiling.
     */
    public int maxSurfaceY() {
        return surfaceBaseY + reliefAmplitude;
    }
}
