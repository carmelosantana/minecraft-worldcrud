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
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
