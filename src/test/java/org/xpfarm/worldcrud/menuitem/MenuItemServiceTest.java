/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.menuitem;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Server-free coverage of the material resolution behind the menu-opener item. */
class MenuItemServiceTest {

    @Test
    void resolvesKnownMaterialsCaseInsensitively() {
        assertEquals(Optional.of(Material.COMPASS), MenuItemService.resolveMaterial("COMPASS"));
        assertEquals(Optional.of(Material.CLOCK), MenuItemService.resolveMaterial(" clock "));
    }

    @Test
    void rejectsUnknownNullBlankAndAir() {
        assertEquals(Optional.empty(), MenuItemService.resolveMaterial(null));
        assertEquals(Optional.empty(), MenuItemService.resolveMaterial(""));
        assertEquals(Optional.empty(), MenuItemService.resolveMaterial("NOT_A_REAL_ITEM"));
        assertEquals(Optional.empty(), MenuItemService.resolveMaterial("AIR"));
    }
}
