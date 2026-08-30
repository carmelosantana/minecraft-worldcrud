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

import org.bukkit.Material;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Server-free coverage of the pure {@link VoidProtection} decision logic: the below-floor rescue
 * threshold and the protected-floor-material predicate.
 */
class VoidProtectionTest {

    @Nested
    @DisplayName("belowSafeThreshold")
    class BelowSafeThreshold {

        @Test
        @DisplayName("true once y drops below world min height")
        void trueBelowMinHeight() {
            assertTrue(VoidProtection.belowSafeThreshold(-64.001, -64));
            assertTrue(VoidProtection.belowSafeThreshold(-70.0, -64));
        }

        @Test
        @DisplayName("false at or above world min height")
        void falseAtOrAboveMinHeight() {
            assertFalse(VoidProtection.belowSafeThreshold(-64.0, -64));
            assertFalse(VoidProtection.belowSafeThreshold(-60.0, -64));
            assertFalse(VoidProtection.belowSafeThreshold(0.0, -64));
        }

        @Test
        @DisplayName("shipped scenario: standing is safe, fallen triggers rescue, exactly at floor is safe")
        void shippedScenario() {
            int worldMinHeight = -64;
            assertFalse(VoidProtection.belowSafeThreshold(-60.0, worldMinHeight));
            assertTrue(VoidProtection.belowSafeThreshold(-70.0, worldMinHeight));
            assertFalse(VoidProtection.belowSafeThreshold(-64.0, worldMinHeight));
        }
    }

    @Nested
    @DisplayName("isProtectedFloor")
    class IsProtectedFloor {

        @Test
        @DisplayName("true for bedrock")
        void trueForBedrock() {
            assertTrue(VoidProtection.isProtectedFloor(Material.BEDROCK));
        }

        @Test
        @DisplayName("false for non-floor materials")
        void falseForOtherMaterials() {
            assertFalse(VoidProtection.isProtectedFloor(Material.DIRT));
            assertFalse(VoidProtection.isProtectedFloor(Material.GRASS_BLOCK));
            assertFalse(VoidProtection.isProtectedFloor(Material.AIR));
        }
    }
}
