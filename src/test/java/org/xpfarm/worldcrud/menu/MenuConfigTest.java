/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.menu;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuConfigTest {

    private static MenuConfig parse(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return MenuConfig.from(config.getConfigurationSection("menu"));
    }

    @Test
    void defaultsWhenSectionAbsent() {
        MenuConfig c = parse("debug-mode: false\n");
        assertTrue(c.enabled());
        assertEquals("Choose a World", c.title());
        assertTrue(c.item().enabled());
        assertEquals("COMPASS", c.item().material());
        assertEquals(8, c.item().slot());
        // No overrides: every world is visible, no icon override, unordered.
        assertTrue(c.isVisible("anything"));
        assertNull(c.iconOverride("anything"));
        assertEquals(Integer.MAX_VALUE, c.order("anything"));
    }

    @Test
    void readsItemAndPerWorldOverrides() {
        MenuConfig c = parse("""
                menu:
                  enabled: true
                  title: '&bPick a World'
                  item:
                    material: CLOCK
                    name: '&aTravel'
                    slot: 4
                  worlds:
                    creative:
                      icon: DIAMOND_PICKAXE
                      order: 0
                    secret:
                      visible: false
                """);
        assertEquals("&bPick a World", c.title());
        assertEquals("CLOCK", c.item().material());
        assertEquals("&aTravel", c.item().name());
        assertEquals(4, c.item().slot());

        assertEquals("DIAMOND_PICKAXE", c.iconOverride("creative"));
        assertEquals(0, c.order("creative"));
        assertTrue(c.isVisible("creative"));

        assertFalse(c.isVisible("secret"));
    }

    @Test
    void featureCanBeDisabledAndSlotIsClamped() {
        MenuConfig c = parse("menu:\n  enabled: false\n  item:\n    slot: 99\n");
        assertFalse(c.enabled());
        assertEquals(8, c.item().slot()); // out-of-range slot clamps to the default
    }
}
