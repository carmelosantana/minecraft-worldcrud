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

import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Biome selection for the {@code MANDELBROT} world type. A named replacement for geobrot's
 * anonymous inline {@code BiomeProvider}: every column is a simple {@link Biome#PLAINS}, since the
 * fractal terrain has no aquatic/beach geometry to key off like {@code IslandBiomeProvider} does.
 *
 * <p>{@link Biome} constants are only referenced inside method bodies (never in static
 * initializers), since they require a running biome registry that isn't available to the pure,
 * server-free unit tests for this package.
 */
public final class MandelbrotBiomeProvider extends BiomeProvider {

    @Override
    public @NotNull Biome getBiome(@NotNull WorldInfo worldInfo, int x, int y, int z) {
        return Biome.PLAINS;
    }

    @Override
    public @NotNull List<Biome> getBiomes(@NotNull WorldInfo worldInfo) {
        return List.of(Biome.PLAINS);
    }
}
