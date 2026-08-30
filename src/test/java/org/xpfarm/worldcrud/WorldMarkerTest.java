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
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-free tests for {@link WorldMarker}, the small per-world type/generator marker WorldCRUD
 * writes into every world folder it creates so {@code reconnect} can auto-detect a plugin-made
 * world's real type. Map serialization is pure; {@link WorldMarker#write}/{@link WorldMarker#read}
 * are exercised against a {@link TempDir} (no Bukkit).
 */
class WorldMarkerTest {

    private static final Logger LOG = Logger.getLogger("WorldMarkerTest");

    @Test
    void toMapRecordsTypeGeneratorAndAuthor() {
        WorldMarker marker = new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC");
        var map = marker.toMap();
        assertEquals("SKYBLOCK_CLASSIC", map.get("type"));
        assertEquals("SKYBLOCK_CLASSIC", map.get("generator"));
        assertEquals("WorldCRUD", map.get("created-by"));
    }

    @Test
    void fromMapRoundTripsNormalWithNoGenerator() {
        WorldMarker original = new WorldMarker(WorldTypes.NORMAL, null);
        WorldMarker parsed = WorldMarker.fromMap(original.toMap());
        assertEquals(WorldTypes.NORMAL, parsed.getType());
        assertNull(parsed.getGenerator());
    }

    @Test
    void fromMapUnknownTypeDefaultsToNormal() {
        WorldMarker parsed = WorldMarker.fromMap(java.util.Map.of("type", "BOGUS"));
        assertEquals(WorldTypes.NORMAL, parsed.getType());
    }

    @Test
    void writeThenReadRoundTrip(@TempDir File worldFolder) {
        WorldMarker marker = new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC");
        assertTrue(marker.write(worldFolder, LOG), "write must succeed into an existing folder");

        File file = new File(worldFolder, WorldMarker.FILE_NAME);
        assertTrue(file.isFile(), "marker file must exist after write");

        WorldMarker read = WorldMarker.read(worldFolder);
        assertNotNull(read);
        assertEquals(WorldTypes.SKYBLOCK_CLASSIC, read.getType());
        assertEquals("SKYBLOCK_CLASSIC", read.getGenerator());
    }

    @Test
    void readReturnsNullWhenNoMarker(@TempDir File worldFolder) {
        assertNull(WorldMarker.read(worldFolder));
    }

    @Test
    void readReturnsNullForNullFolder() {
        assertNull(WorldMarker.read(null));
    }

    @Test
    void readToleratesMalformedYaml(@TempDir File worldFolder) throws IOException {
        Files.writeString(new File(worldFolder, WorldMarker.FILE_NAME).toPath(),
                "type: : : not valid yaml : [");
        // A malformed marker must not throw, and must NOT read as a NORMAL default (which could
        // downgrade a real skyblock world during reconnect) — it reads as "no usable marker".
        assertDoesNotThrow(() -> WorldMarker.read(worldFolder));
        assertNull(WorldMarker.read(worldFolder));
    }

    @Test
    void readReturnsNullForEmptyOrTypelessMarker(@TempDir File worldFolder) throws IOException {
        // An empty/truncated marker has no usable type -> treated as absent, not NORMAL.
        Files.writeString(new File(worldFolder, WorldMarker.FILE_NAME).toPath(), "");
        assertNull(WorldMarker.read(worldFolder));

        Files.writeString(new File(worldFolder, WorldMarker.FILE_NAME).toPath(), "generator: X\n");
        assertNull(WorldMarker.read(worldFolder));
    }

    @Test
    void readReturnsNullForUnrecognizedType(@TempDir File worldFolder) throws IOException {
        Files.writeString(new File(worldFolder, WorldMarker.FILE_NAME).toPath(), "type: BOGUS\n");
        assertNull(WorldMarker.read(worldFolder));
    }

    @Test
    void writeReturnsFalseForMissingFolder() {
        File ghost = new File(System.getProperty("java.io.tmpdir"), "worldcrud-ghost-" + System.nanoTime());
        WorldMarker marker = new WorldMarker(WorldTypes.NORMAL, null);
        assertFalse(marker.write(ghost, LOG), "write must fail (not throw) when the folder is absent");
    }
}
