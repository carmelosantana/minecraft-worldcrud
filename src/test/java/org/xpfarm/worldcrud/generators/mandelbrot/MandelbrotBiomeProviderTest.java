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

import org.bukkit.generator.BiomeProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Class-load test only: {@link MandelbrotBiomeProvider#getBiome} and {@code getBiomes} both need a
 * live Bukkit {@code Biome} registry that this server-free unit test suite cannot construct, so
 * they are verified manually at gate 7a. This test proves the class loads cleanly -- i.e. it never
 * references a {@code Biome} constant from a static initializer, which would throw before a
 * registry exists.
 */
class MandelbrotBiomeProviderTest {

    @Test
    void classLoadsAndConstructsWithoutTouchingBiomeRegistry() {
        MandelbrotBiomeProvider provider = new MandelbrotBiomeProvider();

        assertNotNull(provider);
        assertInstanceOf(BiomeProvider.class, provider);
    }
}
