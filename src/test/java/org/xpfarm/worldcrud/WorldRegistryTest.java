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
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-free tests for {@link WorldRegistry}: pure core-name derivation and a
 * YamlConfiguration-backed save/load round trip via {@link TempDir}.
 *
 * <p>Adoption, auto-load and missing-folder handling depend on Bukkit statics and are
 * runtime-verified at gate 7a (a created world survives a restart); they are not exercised here.
 */
class WorldRegistryTest {

    @Test
    void coreWorldNamesForDefaultLevelName() {
        Set<String> core = WorldRegistry.coreWorldNames("world");
        assertEquals(Set.of("world", "world_nether", "world_the_end"), core);
    }

    @Test
    void coreWorldNamesForCustomLevelName() {
        Set<String> core = WorldRegistry.coreWorldNames("survival");
        assertEquals(Set.of("survival", "survival_nether", "survival_the_end"), core);
    }

    @Test
    void saveLoadRoundTrip(@TempDir Path dir) {
        File file = new File(dir.toFile(), "worlds.yml");
        WorldRegistry registry = new WorldRegistry(file, Logger.getLogger("WorldRegistryTest"));

        WorldEntry normal = new WorldEntry(
                "world", WorldTypes.NORMAL, World.Environment.NORMAL, null, -1,
                new WorldEntry.Spawn(0.5, 64.0, 0.5, 0.0f, 0.0f), Difficulty.NORMAL, true);
        WorldEntry sky = new WorldEntry(
                "skyblock1", WorldTypes.SKYBLOCK_CLASSIC, World.Environment.NORMAL,
                "SKYBLOCK_CLASSIC", 128, null, null, false);

        registry.register(normal); // write-through save
        registry.register(sky);

        assertTrue(file.exists(), "register() must write worlds.yml through to disk");

        WorldRegistry reloaded = new WorldRegistry(file, Logger.getLogger("WorldRegistryTest"));
        reloaded.load();

        assertTrue(reloaded.contains("world"));
        assertTrue(reloaded.contains("skyblock1"));
        assertEquals(normal, reloaded.get("world"));
        assertEquals(sky, reloaded.get("skyblock1"));
        assertEquals(2, reloaded.all().size());
    }

    @Test
    void loadMissingFileYieldsEmptyRegistry(@TempDir Path dir) {
        File file = new File(dir.toFile(), "does-not-exist.yml");
        WorldRegistry registry = new WorldRegistry(file, Logger.getLogger("WorldRegistryTest"));
        registry.load();
        assertTrue(registry.isEmpty());
        assertTrue(registry.all().isEmpty());
    }

    @Test
    void mutationApiPersistsAndUpdates(@TempDir Path dir) {
        File file = new File(dir.toFile(), "worlds.yml");
        WorldRegistry registry = new WorldRegistry(file, Logger.getLogger("WorldRegistryTest"));
        registry.register(new WorldEntry(
                "arena", WorldTypes.NORMAL, World.Environment.NORMAL, null, -1, null, null, true));

        registry.updateBorder("arena", 500);
        registry.updateDifficulty("arena", Difficulty.PEACEFUL);
        registry.setAutoLoad("arena", false);

        WorldRegistry reloaded = new WorldRegistry(file, Logger.getLogger("WorldRegistryTest"));
        reloaded.load();
        WorldEntry entry = reloaded.get("arena");
        assertNotNull(entry);
        assertEquals(500, entry.getBorderRadius());
        assertEquals(Difficulty.PEACEFUL, entry.getDifficulty());
        assertFalse(entry.isAutoLoad());

        registry.remove("arena");
        assertFalse(registry.contains("arena"));
    }
}
