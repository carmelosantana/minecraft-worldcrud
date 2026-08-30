/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-free tests for the pure, Bukkit-free pieces of {@link WorldManager}: the
 * border radius-to-diameter conversion (which must not overflow) and the core-world
 * guard predicate.
 *
 * <p>The NIO folder delete, {@code Files.move}, world reload, and async scheduling in
 * {@link WorldManager} are runtime-only (they touch Bukkit statics and the scheduler) and
 * are verified at gate 7a, not here.
 */
class WorldManagerTest {

    @Test
    void borderDiameterDoublesTheRadius() {
        assertEquals(2.0, WorldManager.borderDiameter(1), 0.0);
        assertEquals(200.0, WorldManager.borderDiameter(100), 0.0);
    }

    @Test
    void borderDiameterDoesNotOverflowForLargeRadius() {
        // The old `borderSize * 2` computed in int overflowed for large radii, producing a
        // negative or wrapped diameter. Widening before the multiply keeps it a correct,
        // positive double.
        double diameter = WorldManager.borderDiameter(1_100_000_000);
        assertEquals(2_200_000_000.0, diameter, 0.0);
        assertTrue(diameter > 0, "diameter must stay positive for a large radius");

        // Sanity: the naive int expression really does overflow, proving the fix matters.
        int overflowed = 1_100_000_000 * 2;
        assertTrue(overflowed < 0, "the naive int multiply is expected to overflow negative");
    }

    @Test
    void isCoreWorldNameMatchesDerivedCoreSet() {
        Set<String> core = WorldRegistry.coreWorldNames("world");
        assertTrue(WorldManager.isCoreWorldName("world", core));
        assertTrue(WorldManager.isCoreWorldName("world_nether", core));
        assertTrue(WorldManager.isCoreWorldName("world_the_end", core));
        assertFalse(WorldManager.isCoreWorldName("skyblock1", core));
        assertFalse(WorldManager.isCoreWorldName(null, core));
    }

    @Test
    void isCustomBorderIsFalseForVanillaDefaultDiameter() {
        // The vanilla default world border is 59,999,968 blocks in diameter. The old
        // `< 60000000` test wrongly flagged this as a ~29,999,984-block custom border on EVERY
        // default world; the predicate must treat the vanilla default as "no custom border".
        assertFalse(WorldManager.isCustomBorder(59_999_968.0));
    }

    @Test
    void isCustomBorderIsTrueForGenuinelySmallerBorder() {
        assertTrue(WorldManager.isCustomBorder(2000.0));
    }

    @Test
    void isCustomBorderTreatsNearDefaultWithinToleranceAsDefault() {
        // A value a hair under the default (floating-point drift) is still the vanilla default,
        // not a deliberately-set custom border.
        assertFalse(WorldManager.isCustomBorder(59_999_967.0));
    }

    @Test
    void generatorForMapsSkyblockToItsGeneratorAndNormalToNone() {
        // Reconnect resolves a type to the generator id it must reattach on (re)load; skyblock
        // carries the custom generator, NORMAL carries none.
        assertEquals("SKYBLOCK_CLASSIC", WorldManager.generatorFor(WorldTypes.SKYBLOCK_CLASSIC));
        assertNull(WorldManager.generatorFor(WorldTypes.NORMAL));
    }
}
