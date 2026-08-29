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

import org.bukkit.Difficulty;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure serialization round-trip tests for {@link WorldEntry}.
 * No running server is required — {@code toMap()}/{@code fromMap()} never touch Bukkit.
 */
class WorldEntryTest {

    @Test
    void roundTripFullEntry() {
        WorldEntry.Spawn spawn = new WorldEntry.Spawn(0.5, 64.0, 0.5, 90.0f, -12.0f);
        WorldEntry entry = new WorldEntry(
                "world",
                WorldTypes.NORMAL,
                World.Environment.NORMAL,
                null,
                256,
                spawn,
                Difficulty.HARD,
                true);

        WorldEntry restored = WorldEntry.fromMap("world", entry.toMap());

        assertEquals(entry, restored);
        assertEquals("world", restored.getName());
        assertEquals(WorldTypes.NORMAL, restored.getType());
        assertEquals(World.Environment.NORMAL, restored.getEnvironment());
        assertNull(restored.getGenerator());
        assertEquals(256, restored.getBorderRadius());
        assertEquals(spawn, restored.getSpawn());
        assertEquals(Difficulty.HARD, restored.getDifficulty());
        assertTrue(restored.isAutoLoad());
    }

    @Test
    void roundTripSkyblockEntry() {
        WorldEntry entry = new WorldEntry(
                "skyblock1",
                WorldTypes.SKYBLOCK_CLASSIC,
                World.Environment.NORMAL,
                "SKYBLOCK_CLASSIC",
                -1,
                null,
                null,
                true);

        Map<String, Object> map = entry.toMap();
        assertEquals("SKYBLOCK_CLASSIC", map.get("generator"));
        assertFalse(map.containsKey("spawn"), "spawn must be absent when there is no override");
        assertFalse(map.containsKey("difficulty"), "difficulty must be absent when unset");

        WorldEntry restored = WorldEntry.fromMap("skyblock1", map);
        assertEquals(entry, restored);
        assertEquals(WorldTypes.SKYBLOCK_CLASSIC, restored.getType());
        assertEquals("SKYBLOCK_CLASSIC", restored.getGenerator());
        assertNull(restored.getSpawn());
        assertNull(restored.getDifficulty());
    }

    @Test
    void roundTripMinimalEntry() {
        WorldEntry entry = new WorldEntry(
                "minimal",
                WorldTypes.NORMAL,
                World.Environment.NORMAL,
                null,
                -1,
                null,
                null,
                false);

        WorldEntry restored = WorldEntry.fromMap("minimal", entry.toMap());
        assertEquals(entry, restored);
        assertFalse(restored.isAutoLoad());
    }

    @Test
    void badEnumStringsAreHandledGracefully() {
        // Deliberately corrupt every enum-backed field; fromMap must default/skip, never throw.
        java.util.Map<String, Object> bad = new java.util.HashMap<>();
        bad.put("type", "NOT_A_TYPE");
        bad.put("environment", "GARBAGE");
        bad.put("generator", null);
        bad.put("border-radius", -1);
        bad.put("difficulty", "NONSENSE");
        bad.put("auto-load", true);

        WorldEntry restored = assertDoesNotThrow(() -> WorldEntry.fromMap("broken", bad));
        assertEquals(WorldTypes.NORMAL, restored.getType(), "bad type defaults to NORMAL");
        assertEquals(World.Environment.NORMAL, restored.getEnvironment(), "bad environment defaults to NORMAL");
        assertNull(restored.getDifficulty(), "bad difficulty is skipped (null)");
        assertTrue(restored.isAutoLoad());
    }

    @Test
    void missingKeysUseDefaults() {
        WorldEntry restored = WorldEntry.fromMap("bare", new java.util.HashMap<>());
        assertEquals("bare", restored.getName());
        assertEquals(WorldTypes.NORMAL, restored.getType());
        assertEquals(World.Environment.NORMAL, restored.getEnvironment());
        assertNull(restored.getGenerator());
        assertEquals(-1, restored.getBorderRadius());
        assertNull(restored.getSpawn());
        assertNull(restored.getDifficulty());
        assertTrue(restored.isAutoLoad(), "auto-load defaults to true when absent");
    }
}
