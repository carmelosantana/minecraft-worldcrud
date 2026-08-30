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

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Owns the single shared superflat creative world: ensures it exists and is registered on enable,
 * applies its calm-builder environment, and answers "is this the creative world?" for the
 * gamemode/inventory swap on the world-change path.
 *
 * <p>All decisions are driven by the live {@code creative-world} config section (read through
 * {@link #settings()} every time, so {@code /worldcrud reload} takes effect), so the parse and the
 * {@link #isCreativeWorld(String, CreativeSettings)} predicate are pulled out as pure, server-free
 * pieces that are unit-tested; the world creation and environment application are runtime-verified
 * at gate 7a.
 */
public final class CreativeWorldService {

    private static final String CONFIG_SECTION = "creative-world";

    private final WorldCRUDPlugin plugin;
    private final WorldManager worldManager;

    public CreativeWorldService(WorldCRUDPlugin plugin, WorldManager worldManager) {
        this.plugin = plugin;
        this.worldManager = worldManager;
    }

    /** Live settings parsed from the plugin config's {@code creative-world} section. */
    public CreativeSettings settings() {
        return CreativeSettings.from(plugin.getConfig().getConfigurationSection(CONFIG_SECTION));
    }

    public boolean isEnabled() {
        return settings().enabled();
    }

    public String worldName() {
        return settings().worldName();
    }

    public String icon() {
        return settings().icon();
    }

    /** The gamemode forced on players inside the creative world. */
    public GameMode creativeGameMode() {
        return GameMode.CREATIVE;
    }

    /** Whether {@code worldName} is the (enabled) creative world. */
    public boolean isCreativeWorld(String worldName) {
        return isCreativeWorld(worldName, settings());
    }

    /** Pure form of {@link #isCreativeWorld(String)}: matches only the configured name, only when
     * the feature is enabled. */
    public static boolean isCreativeWorld(String worldName, CreativeSettings settings) {
        return settings.enabled() && settings.worldName().equals(worldName);
    }

    /**
     * Ensure the creative world exists, is registered (so it auto-loads on later boots), opts out of
     * sticky-logout, and carries the calm-builder environment. A no-op when the feature is disabled.
     * Runtime-only (Bukkit statics); safe to call once from {@code onEnable} after the registry
     * startup sequence has run.
     */
    public void ensureWorld() {
        CreativeSettings s = settings();
        if (!s.enabled()) {
            plugin.logDebug("Creative world disabled; not creating one.");
            return;
        }
        String name = s.worldName();
        WorldRegistry registry = worldManager.getRegistry();

        World world = Bukkit.getWorld(name);
        if (world == null && !registry.contains(name)) {
            plugin.getLogger().info("Creating shared creative world '" + name + "' (superflat).");
            if (!worldManager.createWorld(name, WorldTypes.FLAT)) {
                plugin.getLogger().warning("Could not create creative world '" + name
                        + "'; the creative feature will be inactive until this is resolved.");
                return;
            }
            world = Bukkit.getWorld(name);
        } else if (world == null) {
            // Registered but not loaded (e.g. auto-load was skipped). Load it now.
            worldManager.loadWorld(name);
            world = Bukkit.getWorld(name);
        }

        ensureStickyOptOut(name);

        if (world != null) {
            applyEnvironment(world);
        }
    }

    /**
     * Write the sticky-logout opt-out for the creative world if the admin has not already set a
     * value there. Honors the {@code sticky-logout.worlds.<name>.enabled: false} shape shipped in
     * {@code config.yml}, so a player who logs out in creative returns to the main world, not back
     * into creative.
     */
    private void ensureStickyOptOut(String name) {
        String path = "sticky-logout.worlds." + name + ".enabled";
        if (!plugin.getConfig().contains(path)) {
            plugin.getConfig().set(path, false);
            plugin.saveConfig();
            plugin.logDebug("Creative world '" + name + "' opted out of sticky-logout.");
        }
    }

    /**
     * Apply the calm-builder defaults: peaceful (no hostile mobs), no PvP, no fire spread, a frozen
     * day and clear weather. Building is deliberately open/trust-based, so no protection is applied.
     * Idempotent — re-applied on every enable. The difficulty is written through the registry so
     * {@code info} stays accurate across restarts.
     */
    private void applyEnvironment(World world) {
        world.setDifficulty(Difficulty.PEACEFUL);
        worldManager.getRegistry().updateDifficulty(world.getName(), Difficulty.PEACEFUL);
        world.setPVP(false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setStorm(false);
        world.setThundering(false);
        world.setTime(1000L); // morning
        plugin.logDebug("Applied calm-builder environment to creative world '" + world.getName() + "'.");
    }

    /**
     * Parsed {@code creative-world} config: whether the feature is on, the world's name, and the
     * menu icon material name. Pure holder with a server-free {@link #from} parser.
     */
    public record CreativeSettings(boolean enabled, String worldName, String icon,
                                    boolean voidProtection, boolean protectFloor) {

        static final String DEFAULT_NAME = "creative";
        static final String DEFAULT_ICON = "GRASS_BLOCK";
        static final boolean DEFAULT_VOID_PROTECTION = true;
        static final boolean DEFAULT_PROTECT_FLOOR = true;

        /** Preserves existing 3-arg call sites; defaults both protection flags on. */
        public CreativeSettings(boolean enabled, String worldName, String icon) {
            this(enabled, worldName, icon, DEFAULT_VOID_PROTECTION, DEFAULT_PROTECT_FLOOR);
        }

        public static CreativeSettings from(ConfigurationSection section) {
            if (section == null) {
                return new CreativeSettings(true, DEFAULT_NAME, DEFAULT_ICON, true, true);
            }
            boolean enabled = section.getBoolean("enabled", true);
            String name = trimmedOr(section.getString("name"), DEFAULT_NAME);
            String icon = trimmedOr(section.getString("icon"), DEFAULT_ICON);
            boolean voidProtection = section.getBoolean("void-protection", DEFAULT_VOID_PROTECTION);
            boolean protectFloor = section.getBoolean("protect-floor", DEFAULT_PROTECT_FLOOR);
            return new CreativeSettings(enabled, name, icon, voidProtection, protectFloor);
        }

        private static String trimmedOr(String value, String fallback) {
            if (value == null || value.trim().isEmpty()) {
                return fallback;
            }
            return value.trim();
        }
    }
}
