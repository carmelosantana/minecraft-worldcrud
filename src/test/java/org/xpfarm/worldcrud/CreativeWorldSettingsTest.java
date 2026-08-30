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

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Server-free coverage of {@link CreativeWorldService.CreativeSettings} parsing and the
 * pure {@link CreativeWorldService#isCreativeWorld(String, CreativeWorldService.CreativeSettings)}
 * predicate. YamlConfiguration parses without a running server, as the M1 registry tests already
 * rely on.
 */
class CreativeWorldSettingsTest {

    private static CreativeWorldService.CreativeSettings parse(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return CreativeWorldService.CreativeSettings.from(config.getConfigurationSection("creative-world"));
    }

    @Test
    void defaultsWhenSectionAbsent() {
        CreativeWorldService.CreativeSettings s = parse("debug-mode: false\n");
        assertTrue(s.enabled());
        assertEquals("creative", s.worldName());
        assertEquals("GRASS_BLOCK", s.icon());
        assertTrue(s.voidProtection());
        assertTrue(s.protectFloor());
    }

    @Test
    void defaultsWhenSectionPresentButKeysAbsent() {
        CreativeWorldService.CreativeSettings s = parse(
                "creative-world:\n  enabled: false\n  name: build\n  icon: DIAMOND_PICKAXE\n");
        assertTrue(s.voidProtection());
        assertTrue(s.protectFloor());
    }

    @Test
    void readsExplicitValues() {
        CreativeWorldService.CreativeSettings s = parse(
                "creative-world:\n  enabled: false\n  name: build\n  icon: DIAMOND_PICKAXE\n");
        assertFalse(s.enabled());
        assertEquals("build", s.worldName());
        assertEquals("DIAMOND_PICKAXE", s.icon());
    }

    @Test
    void explicitFalseVoidProtectionAndProtectFloorAreHonored() {
        CreativeWorldService.CreativeSettings s = parse(
                "creative-world:\n  void-protection: false\n  protect-floor: false\n");
        assertFalse(s.voidProtection());
        assertFalse(s.protectFloor());
    }

    @Test
    void blankNameFallsBackToDefault() {
        CreativeWorldService.CreativeSettings s = parse("creative-world:\n  name: '   '\n");
        assertEquals("creative", s.worldName());
    }

    @Test
    void isCreativeWorldMatchesOnlyTheConfiguredNameAndOnlyWhenEnabled() {
        CreativeWorldService.CreativeSettings enabled =
                new CreativeWorldService.CreativeSettings(true, "creative", "GRASS_BLOCK");
        assertTrue(CreativeWorldService.isCreativeWorld("creative", enabled));
        assertFalse(CreativeWorldService.isCreativeWorld("world", enabled));
        assertFalse(CreativeWorldService.isCreativeWorld(null, enabled));

        CreativeWorldService.CreativeSettings disabled =
                new CreativeWorldService.CreativeSettings(false, "creative", "GRASS_BLOCK");
        assertFalse(CreativeWorldService.isCreativeWorld("creative", disabled));
    }
}
