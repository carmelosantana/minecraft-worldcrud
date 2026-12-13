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
import org.xpfarm.worldcrud.menu.MenuConfig;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuServiceTest {

    private static final CreativeWorldService.CreativeSettings CREATIVE =
            new CreativeWorldService.CreativeSettings(true, "creative", "DIAMOND_PICKAXE");

    private static MenuConfig config(String yaml) {
        YamlConfiguration c = new YamlConfiguration();
        try {
            c.loadFromString(yaml);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return MenuConfig.from(c.getConfigurationSection("menu"));
    }

    private static Map<String, WorldTypes> worlds(Object... pairs) {
        Map<String, WorldTypes> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (WorldTypes) pairs[i + 1]);
        }
        return map;
    }

    private static List<String> names(List<WorldMenuEntry> entries) {
        return entries.stream().map(WorldMenuEntry::worldName).toList();
    }

    @Test
    void excludesNetherAndEndDimensionChildren() {
        Map<String, WorldTypes> w = worlds(
                "world", WorldTypes.NORMAL,
                "world_nether", WorldTypes.NORMAL,
                "world_the_end", WorldTypes.NORMAL);
        List<WorldMenuEntry> entries = MenuService.buildEntries(
                w, config("menu: {}\n"), CREATIVE, p -> true, n -> true);
        assertEquals(List.of("world"), names(entries));
    }

    @Test
    void dropsWorldsFilteredByPermissionVisibilityAndLoadedState() {
        Map<String, WorldTypes> w = worlds(
                "world", WorldTypes.NORMAL,
                "secret", WorldTypes.NORMAL,
                "locked", WorldTypes.NORMAL,
                "dormant", WorldTypes.NORMAL);
        MenuConfig cfg = config("menu:\n  worlds:\n    secret:\n      visible: false\n");
        Predicate<String> hasPerm = p -> !p.equals(MenuService.worldPermission("locked"));
        Set<String> loaded = Set.of("world", "secret", "locked"); // dormant not loaded
        List<WorldMenuEntry> entries = MenuService.buildEntries(
                w, cfg, CREATIVE, hasPerm, loaded::contains);
        assertEquals(List.of("world"), names(entries));
    }

    @Test
    void ordersByConfigOrderThenAlphabetically() {
        Map<String, WorldTypes> w = worlds(
                "zulu", WorldTypes.NORMAL,
                "alpha", WorldTypes.NORMAL,
                "creative", WorldTypes.FLAT);
        // creative pinned to order 0; the rest fall back to alphabetical.
        MenuConfig cfg = config("menu:\n  worlds:\n    creative:\n      order: 0\n");
        List<WorldMenuEntry> entries = MenuService.buildEntries(
                w, cfg, CREATIVE, p -> true, n -> true);
        assertEquals(List.of("creative", "alpha", "zulu"), names(entries));
    }

    @Test
    void resolvesIconsFromCreativeTypeAndOverride() {
        Map<String, WorldTypes> w = worlds(
                "world", WorldTypes.NORMAL,
                "sb", WorldTypes.SKYBLOCK_CLASSIC,
                "creative", WorldTypes.FLAT,
                "custom", WorldTypes.NORMAL);
        MenuConfig cfg = config("menu:\n  worlds:\n    custom:\n      icon: BEACON\n");
        List<WorldMenuEntry> entries = MenuService.buildEntries(
                w, cfg, CREATIVE, p -> true, n -> true);
        Map<String, String> icon = new LinkedHashMap<>();
        for (WorldMenuEntry e : entries) {
            icon.put(e.worldName(), e.icon());
        }
        assertEquals("GRASS_BLOCK", icon.get("world"));       // NORMAL default
        assertEquals("OAK_SAPLING", icon.get("sb"));          // skyblock default
        assertEquals("DIAMOND_PICKAXE", icon.get("creative")); // creative settings icon
        assertEquals("BEACON", icon.get("custom"));           // config override wins
    }

    @Test
    void everyEntryCarriesItsPerWorldPermission() {
        List<WorldMenuEntry> entries = MenuService.buildEntries(
                worlds("world", WorldTypes.NORMAL), config("menu: {}\n"), CREATIVE, p -> true, n -> true);
        assertTrue(entries.get(0).permission().equals("worldcrud.menu.world.world"));
    }

    @Test
    void menuGateRequiresTheUsePermission() {
        assertTrue(MenuService.mayUseMenu(p -> p.equals("worldcrud.menu")));
        assertFalse(MenuService.mayUseMenu(p -> false));
        // A per-world node alone does not grant the menu.
        assertFalse(MenuService.mayUseMenu(p -> p.startsWith("worldcrud.menu.world.")));
    }
}
