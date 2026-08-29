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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the server-free serialization and transform logic behind sticky-logout's stored
 * {@link LogoutLocation}: {@code toMap()}/{@code fromMap()} round-trips (the
 * {@code playerdata.yml} schema) and the in-memory rename-references transform that
 * {@link PlayerDataManager#renameWorldReferences(String, String)} delegates to.
 *
 * <p>The event-driven restore/teleport on join and offline-UUID resolution in the
 * {@code playerdata} command call {@code Bukkit} statics and are runtime-only (verified at
 * gate 7a); they are deliberately not exercised here (no MockBukkit dependency).
 */
class LogoutLocationTest {

    @Nested
    @DisplayName("full-coordinate round-trip")
    class FullCoords {

        @Test
        void toMapThenFromMapPreservesEveryField() {
            LogoutLocation original = new LogoutLocation("world_nether", 1.5, 64.0, -3.25, 90.0f, -12.5f);

            LogoutLocation restored = LogoutLocation.fromMap(original.toMap());

            assertEquals("world_nether", restored.getWorld());
            assertEquals(1.5, restored.getX());
            assertEquals(64.0, restored.getY());
            assertEquals(-3.25, restored.getZ());
            assertEquals(90.0f, restored.getYaw());
            assertEquals(-12.5f, restored.getPitch());
            assertTrue(restored.hasCoords());
        }

        @Test
        void toMapCarriesTheCoordinateKeys() {
            Map<String, Object> map = new LogoutLocation("w", 2.0, 3.0, 4.0, 5.0f, 6.0f).toMap();

            assertEquals("w", map.get("world"));
            assertEquals(2.0, ((Number) map.get("x")).doubleValue());
            assertEquals(3.0, ((Number) map.get("y")).doubleValue());
            assertEquals(4.0, ((Number) map.get("z")).doubleValue());
            assertEquals(5.0, ((Number) map.get("yaw")).doubleValue());
            assertEquals(6.0, ((Number) map.get("pitch")).doubleValue());
        }

        @Test
        void fromMapToleratesIntegerNumbersAsYamlDeserializesThem() {
            // SnakeYAML deserializes whole numbers as Integer, not Double.
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("world", "world");
            map.put("x", 10);
            map.put("y", 70);
            map.put("z", -8);
            map.put("yaw", 0);
            map.put("pitch", 0);

            LogoutLocation restored = LogoutLocation.fromMap(map);

            assertEquals(10.0, restored.getX());
            assertEquals(70.0, restored.getY());
            assertEquals(-8.0, restored.getZ());
            assertTrue(restored.hasCoords());
        }
    }

    @Nested
    @DisplayName("world-only (legacy last-worlds) entries")
    class WorldOnly {

        @Test
        void worldOnlyRoundTripsWithoutCoordinates() {
            LogoutLocation original = LogoutLocation.worldOnly("legacy_world");

            LogoutLocation restored = LogoutLocation.fromMap(original.toMap());

            assertEquals("legacy_world", restored.getWorld());
            assertFalse(restored.hasCoords());
        }

        @Test
        void fromMapWithoutCoordinateKeysIsWorldOnly() {
            Map<String, Object> map = new HashMap<>();
            map.put("world", "spawn");

            LogoutLocation restored = LogoutLocation.fromMap(map);

            assertEquals("spawn", restored.getWorld());
            assertFalse(restored.hasCoords());
        }
    }

    @Nested
    @DisplayName("malformed input")
    class Malformed {

        @Test
        void fromMapReturnsNullWhenWorldMissing() {
            Map<String, Object> map = new HashMap<>();
            map.put("x", 1.0);

            assertNull(LogoutLocation.fromMap(map));
        }

        @Test
        void fromMapReturnsNullForNullMap() {
            assertNull(LogoutLocation.fromMap(null));
        }
    }

    @Nested
    @DisplayName("withWorld")
    class WithWorld {

        @Test
        void withWorldRewritesWorldButKeepsCoordinates() {
            LogoutLocation original = new LogoutLocation("old", 1.0, 2.0, 3.0, 4.0f, 5.0f);

            LogoutLocation renamed = original.withWorld("new");

            assertEquals("new", renamed.getWorld());
            assertEquals(1.0, renamed.getX());
            assertEquals(2.0, renamed.getY());
            assertEquals(3.0, renamed.getZ());
            assertEquals(4.0f, renamed.getYaw());
            assertEquals(5.0f, renamed.getPitch());
            assertTrue(renamed.hasCoords());
        }

        @Test
        void withWorldPreservesTheWorldOnlyFlag() {
            LogoutLocation renamed = LogoutLocation.worldOnly("old").withWorld("new");

            assertEquals("new", renamed.getWorld());
            assertFalse(renamed.hasCoords());
        }
    }

    @Nested
    @DisplayName("renameReferences transform over an in-memory map")
    class RenameReferences {

        @Test
        void rewritesOnlyMatchingWorldAndReturnsCount() {
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            UUID c = UUID.randomUUID();
            Map<UUID, LogoutLocation> store = new HashMap<>();
            store.put(a, new LogoutLocation("old", 1.0, 2.0, 3.0, 0f, 0f));
            store.put(b, new LogoutLocation("old", 4.0, 5.0, 6.0, 0f, 0f));
            store.put(c, new LogoutLocation("other", 7.0, 8.0, 9.0, 0f, 0f));

            int changed = LogoutLocation.renameReferences(store, "old", "fresh");

            assertEquals(2, changed);
            assertEquals("fresh", store.get(a).getWorld());
            assertEquals("fresh", store.get(b).getWorld());
            assertEquals("other", store.get(c).getWorld());
            // coordinates survive the rename
            assertEquals(1.0, store.get(a).getX());
            assertEquals(6.0, store.get(b).getZ());
        }

        @Test
        void noMatchesReturnsZeroAndLeavesStoreUntouched() {
            UUID a = UUID.randomUUID();
            Map<UUID, LogoutLocation> store = new HashMap<>();
            store.put(a, new LogoutLocation("present", 1.0, 2.0, 3.0, 0f, 0f));

            int changed = LogoutLocation.renameReferences(store, "absent", "fresh");

            assertEquals(0, changed);
            assertEquals("present", store.get(a).getWorld());
        }

        @Test
        void renamingToTheSameNameIsANoOp() {
            UUID a = UUID.randomUUID();
            Map<UUID, LogoutLocation> store = new HashMap<>();
            store.put(a, LogoutLocation.worldOnly("same"));

            assertEquals(0, LogoutLocation.renameReferences(store, "same", "same"));
        }
    }
}
