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

import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-logic coverage for {@link WorldInventoryService}. The inventory (de)serialization itself
 * touches Bukkit's ItemStack registry and needs a running server, so it is exercised at gate 7a,
 * not here; only the server-free gamemode-name parsing is unit-tested.
 */
class WorldInventoryServiceTest {

    @Test
    void parsesEveryGameModeNameCaseInsensitively() {
        assertEquals(Optional.of(GameMode.SURVIVAL), WorldInventoryService.parseGameMode("SURVIVAL"));
        assertEquals(Optional.of(GameMode.CREATIVE), WorldInventoryService.parseGameMode("creative"));
        assertEquals(Optional.of(GameMode.ADVENTURE), WorldInventoryService.parseGameMode("Adventure"));
        assertEquals(Optional.of(GameMode.SPECTATOR), WorldInventoryService.parseGameMode(" spectator "));
    }

    @Test
    void parseGameModeRejectsUnknownNullAndBlank() {
        assertEquals(Optional.empty(), WorldInventoryService.parseGameMode(null));
        assertEquals(Optional.empty(), WorldInventoryService.parseGameMode(""));
        assertEquals(Optional.empty(), WorldInventoryService.parseGameMode("   "));
        assertEquals(Optional.empty(), WorldInventoryService.parseGameMode("BUILDER"));
    }

    @Test
    void reconcileJoinNeverCapturesCreativeInventoryAsSurvival() {
        // Fresh entry into creative: the live inventory is survival, so capture it and swap.
        assertEquals(WorldInventoryService.JoinReconcile.ENTER_CREATIVE,
                WorldInventoryService.reconcileJoin(true, WorldInventoryService.PROFILE_SURVIVAL));
        // Rejoining creative already marked creative (reload/crash recovery): keep the live creative
        // inventory, do NOT re-capture — this is the anti-dupe fix.
        assertEquals(WorldInventoryService.JoinReconcile.KEEP_CREATIVE,
                WorldInventoryService.reconcileJoin(true, WorldInventoryService.PROFILE_CREATIVE));
        // Marked creative but spawned outside creative: restore survival without capturing.
        assertEquals(WorldInventoryService.JoinReconcile.RESTORE_SURVIVAL,
                WorldInventoryService.reconcileJoin(false, WorldInventoryService.PROFILE_CREATIVE));
        // Ordinary survival join.
        assertEquals(WorldInventoryService.JoinReconcile.KEEP_SURVIVAL,
                WorldInventoryService.reconcileJoin(false, WorldInventoryService.PROFILE_SURVIVAL));
    }

    @Test
    void reconcileJoinTreatsUnknownOrNullProfileAsSurvival() {
        assertEquals(WorldInventoryService.JoinReconcile.ENTER_CREATIVE,
                WorldInventoryService.reconcileJoin(true, null));
        assertEquals(WorldInventoryService.JoinReconcile.KEEP_SURVIVAL,
                WorldInventoryService.reconcileJoin(false, "nonsense"));
    }

    // ------------------------------------------------------------------ transactional store

    private static final Logger LOG = Logger.getLogger("WorldInventoryServiceTest");
    private static final Instant NOW = Instant.parse("2026-12-13T10:15:30Z");

    @Test
    void decodeSlotsTreatsAbsentAsEmptyAndKeepsEmptySlots() throws Exception {
        assertArrayEquals(new ItemStack[4], WorldInventoryService.decodeSlots(null, 4, "armor"));
        assertArrayEquals(new ItemStack[4],
                WorldInventoryService.decodeSlots(Arrays.asList(null, null), 4, "armor"));
    }

    @Test
    void decodeSlotsRejectsCorruptDataInsteadOfDroppingIt() {
        // Before the fix a non-item entry silently became an empty slot (item loss).
        assertThrows(WorldInventoryService.CorruptProfileException.class,
                () -> WorldInventoryService.decodeSlots(List.of("DIAMOND x64"), 36, "storage"));
        assertThrows(WorldInventoryService.CorruptProfileException.class,
                () -> WorldInventoryService.decodeSlots("not a list", 36, "storage"));
        assertThrows(WorldInventoryService.CorruptProfileException.class,
                () -> WorldInventoryService.decodeSlots(Arrays.asList(new Object[5]), 4, "armor"));
    }

    @Test
    void readProfileOfMissingSectionIsEmptyAndCorruptOffhandThrows() throws Exception {
        WorldInventoryService.ProfileContents empty = WorldInventoryService.readProfile(null);
        assertEquals(36, empty.storage().length);
        assertNull(empty.offhand());

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("p.offhand", "garbage");
        assertThrows(WorldInventoryService.CorruptProfileException.class,
                () -> WorldInventoryService.readProfile(yaml.getConfigurationSection("p")));
    }

    @Test
    void corruptStoreIsQuarantinedNotOverwritten(@TempDir File dir) throws IOException {
        File file = new File(dir, "inventories.yml");
        String garbage = "players: [unclosed\n  : : :";
        Files.writeString(file.toPath(), garbage, StandardCharsets.UTF_8);

        WorldInventoryService.LoadResult result = WorldInventoryService.loadOrQuarantine(file, LOG, NOW);

        assertFalse(result.locked());
        assertTrue(result.yaml().getKeys(false).isEmpty());
        assertFalse(file.exists(), "the corrupt file must be moved aside");
        Path quarantined = AtomicFiles.quarantinePath(file.toPath(), NOW);
        assertEquals(garbage, Files.readString(quarantined, StandardCharsets.UTF_8));
    }

    @Test
    void validStoreLoadsAndMissingStoreStartsEmpty(@TempDir File dir) throws IOException {
        File file = new File(dir, "inventories.yml");
        assertTrue(WorldInventoryService.loadOrQuarantine(file, LOG, NOW).yaml().getKeys(false).isEmpty());

        Files.writeString(file.toPath(), "players:\n  abc:\n    active-profile: creative\n");
        WorldInventoryService.LoadResult result = WorldInventoryService.loadOrQuarantine(file, LOG, NOW);
        assertEquals("creative", result.yaml().getString("players.abc.active-profile"));
        assertTrue(file.exists());
    }

    @Test
    void atomicWriteReplacesContentAndLeavesNoTempFiles(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("inventories.yml");
        Files.writeString(target, "old");
        AtomicFiles.write(target, "new");
        assertEquals("new", Files.readString(target));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(List.of(target), files.toList());
        }
    }

    @Test
    void atomicWriteFailureLeavesTheOriginalIntact(@TempDir Path dir) throws IOException {
        // The target is a non-empty directory, so the final move must fail.
        Path target = Files.createDirectories(dir.resolve("inventories.yml"));
        Files.writeString(target.resolve("keep"), "precious");
        assertThrows(IOException.class, () -> AtomicFiles.write(target, "new"));
        assertEquals("precious", Files.readString(target.resolve("keep")));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(List.of(target), files.toList(), "temp file must be cleaned up");
        }
    }
}
