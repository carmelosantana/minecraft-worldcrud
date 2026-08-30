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

import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Biome selection for the {@code SKYBLOCK_ISLAND} world type. A custom void generator otherwise
 * gets a no-spawn default biome, so this is what drives aquatic mob spawning (fish, dolphins,
 * drowned in the lagoon; turtles on the beach).
 *
 * <p>Delegates all geometry to {@link IslandShape#classify(int, int)} so this can never disagree
 * with {@link IslandSkyblockGenerator} about where land, beach, water, and void fall.
 *
 * <p>{@link Biome} constants are only referenced inside method bodies (never in static
 * initializers), since they require a running biome registry that isn't available to the pure,
 * server-free unit tests for {@link IslandShape}.
 */
public final class IslandBiomeProvider extends BiomeProvider {

    @Override
    public @NotNull Biome getBiome(@NotNull WorldInfo worldInfo, int x, int y, int z) {
        IslandShape.ColumnType type = IslandShape.classify(x, z);
        return switch (type) {
            case WATER -> Biome.WARM_OCEAN;
            case PRIMARY_LAND, SECONDARY_LAND, BEACH, WALL -> Biome.BEACH;
            case VOID -> Biome.PLAINS;
        };
    }

    @Override
    public @NotNull List<Biome> getBiomes(@NotNull WorldInfo worldInfo) {
        return List.of(Biome.BEACH, Biome.WARM_OCEAN, Biome.PLAINS);
    }
}
