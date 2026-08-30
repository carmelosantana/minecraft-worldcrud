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

import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parsed {@code menu} config: the feature toggle, the menu title, the join-item spec, and per-world
 * visibility/icon/order overrides. The content itself is always derived from the live world
 * registry at open time; this only carries the presentation overrides an admin can set.
 *
 * <p>{@link #from(ConfigurationSection)} parses without a running server (YamlConfiguration is
 * server-free), so it is unit-tested. Every field has a sensible default so a server with no
 * {@code menu} section still gets a working, compass-opened menu of every world.
 */
public record MenuConfig(boolean enabled, String title, MenuItemSpec item,
                         Map<String, WorldOverride> worlds) {

    static final String DEFAULT_TITLE = "Choose a World";

    public MenuConfig {
        worlds = worlds == null ? Map.of() : Map.copyOf(worlds);
    }

    /** Whether {@code world} may appear in the menu (default true unless an override hides it). */
    public boolean isVisible(String world) {
        WorldOverride override = worlds.get(world);
        return override == null || override.visible() == null || override.visible();
    }

    /** The configured icon override for {@code world}, or {@code null} if none. */
    public String iconOverride(String world) {
        WorldOverride override = worlds.get(world);
        return override == null ? null : override.icon();
    }

    /** The configured sort order for {@code world}; unordered worlds sort after ordered ones. */
    public int order(String world) {
        WorldOverride override = worlds.get(world);
        if (override == null || override.order() == null) {
            return Integer.MAX_VALUE;
        }
        return override.order();
    }

    public static MenuConfig from(ConfigurationSection section) {
        if (section == null) {
            return new MenuConfig(true, DEFAULT_TITLE, MenuItemSpec.defaults(), Map.of());
        }
        boolean enabled = section.getBoolean("enabled", true);
        String title = trimmedOr(section.getString("title"), DEFAULT_TITLE);
        MenuItemSpec item = MenuItemSpec.from(section.getConfigurationSection("item"));

        Map<String, WorldOverride> worlds = new LinkedHashMap<>();
        ConfigurationSection worldsSection = section.getConfigurationSection("worlds");
        if (worldsSection != null) {
            for (String name : worldsSection.getKeys(false)) {
                ConfigurationSection ws = worldsSection.getConfigurationSection(name);
                if (ws != null) {
                    worlds.put(name, WorldOverride.from(ws));
                }
            }
        }
        return new MenuConfig(enabled, title, item, worlds);
    }

    private static String trimmedOr(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    /** The physical menu-opener item given on join. */
    public record MenuItemSpec(boolean enabled, String material, String name, int slot) {

        static final String DEFAULT_MATERIAL = "COMPASS";
        static final String DEFAULT_NAME = "&bWorld Menu";
        static final int DEFAULT_SLOT = 8;

        static MenuItemSpec defaults() {
            return new MenuItemSpec(true, DEFAULT_MATERIAL, DEFAULT_NAME, DEFAULT_SLOT);
        }

        static MenuItemSpec from(ConfigurationSection section) {
            if (section == null) {
                return defaults();
            }
            boolean enabled = section.getBoolean("enabled", true);
            String material = trimmedOr(section.getString("material"), DEFAULT_MATERIAL);
            String name = trimmedOr(section.getString("name"), DEFAULT_NAME);
            int slot = clampSlot(section.getInt("slot", DEFAULT_SLOT));
            return new MenuItemSpec(enabled, material, name, slot);
        }

        /** Hotbar slots are 0-8; a value outside that range falls back to the default hotbar slot. */
        static int clampSlot(int slot) {
            return slot >= 0 && slot <= 8 ? slot : DEFAULT_SLOT;
        }
    }

    /** Per-world presentation override; every field is nullable ("not set → use the default"). */
    public record WorldOverride(Boolean visible, String icon, Integer order) {

        static WorldOverride from(ConfigurationSection section) {
            Boolean visible = section.contains("visible") ? section.getBoolean("visible") : null;
            String icon = section.getString("icon");
            if (icon != null && icon.trim().isEmpty()) {
                icon = null;
            }
            Integer order = section.contains("order") ? section.getInt("order") : null;
            return new WorldOverride(visible, icon == null ? null : icon.trim(), order);
        }
    }
}
