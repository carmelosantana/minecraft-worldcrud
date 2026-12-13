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
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import net.kyori.adventure.text.format.NamedTextColor;
import org.xpfarm.worldcrud.menu.MenuConfig;
import org.xpfarm.worldcrud.menu.WorldMenu;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;
import org.xpfarm.worldcrud.render.BedrockBridge;
import org.xpfarm.worldcrud.render.MenuRenderer;
import org.xpfarm.worldcrud.render.WorldSelectionSink;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Builds the native world-jump menu's content from the live world registry and drives the render →
 * select → teleport flow. Bedrock players get a Cumulus form; everyone else gets a Java chest; the
 * teleport is direct in-process (WorldManager), so the creative gamemode/inventory swap fires
 * through the world-change listener with no command round-trip.
 *
 * <p>The content rules — exclude {@code _nether}/{@code _the_end} dimension children, drop worlds
 * the player lacks the per-world menu permission for or that config hides, resolve each icon, and
 * order by config then alphabetically — live in the pure, server-free {@link #buildEntries} so they
 * are unit-tested; the Bukkit wiring around them is runtime-verified.
 */
public final class MenuService implements WorldSelectionSink {

    /** Permission to open the menu and receive the join item. */
    public static final String USE_PERMISSION = "worldcrud.menu";
    private static final String WORLD_PERMISSION_PREFIX = "worldcrud.menu.world.";
    private static final String NETHER_SUFFIX = "_nether";
    private static final String END_SUFFIX = "_the_end";

    private static final String ICON_NORMAL = "GRASS_BLOCK";
    private static final String ICON_FLAT = "GRASS_BLOCK";
    private static final String ICON_SKYBLOCK = "OAK_SAPLING";
    private static final String ICON_ISLAND = "TURTLE_EGG";
    private static final String ICON_MANDELBROT = "AMETHYST_CLUSTER";
    private static final String ICON_FALLBACK = "COMPASS";

    private final WorldCRUDPlugin plugin;
    private final WorldManager worldManager;
    private final CreativeWorldService creativeWorldService;
    private final BedrockBridge bridge;

    private MenuRenderer chestRenderer;
    private MenuRenderer bedrockRenderer;

    public MenuService(WorldCRUDPlugin plugin, WorldManager worldManager,
                       CreativeWorldService creativeWorldService, BedrockBridge bridge) {
        this.plugin = plugin;
        this.worldManager = worldManager;
        this.creativeWorldService = creativeWorldService;
        this.bridge = bridge;
    }

    public void setRenderers(MenuRenderer chestRenderer, MenuRenderer bedrockRenderer) {
        this.chestRenderer = chestRenderer;
        this.bedrockRenderer = bedrockRenderer;
    }

    /** The per-world menu permission node for {@code worldName}. */
    public static String worldPermission(String worldName) {
        return WORLD_PERMISSION_PREFIX + worldName;
    }

    /**
     * Whether a holder of these permissions may open the world menu ({@value #USE_PERMISSION}).
     * Pure, so the gate is unit-tested; every entry point (menu item, command, {@link #open}) uses it.
     */
    public static boolean mayUseMenu(Predicate<String> hasPermission) {
        return hasPermission.test(USE_PERMISSION);
    }

    /** Open the world-jump menu for {@code player} on the platform-appropriate renderer. */
    public void open(Player player) {
        if (!mayUseMenu(player::hasPermission)) {
            plugin.sendMessage(player, "You do not have permission to use the world menu.", NamedTextColor.RED);
            return;
        }
        MenuConfig config = config();
        if (!config.enabled()) {
            plugin.sendMessage(player, "The world menu is disabled.", NamedTextColor.RED);
            return;
        }
        WorldMenu menu = buildMenu(player, config);
        if (menu.entries().isEmpty()) {
            plugin.sendMessage(player, "No worlds are available to travel to.", NamedTextColor.YELLOW);
            return;
        }
        rendererFor(player).open(player, menu);
    }

    private MenuConfig config() {
        return MenuConfig.from(plugin.getConfig().getConfigurationSection("menu"));
    }

    /** Live settings currently drive the build; exposed for the join-item listener. */
    public MenuConfig menuConfig() {
        return config();
    }

    private WorldMenu buildMenu(Player player, MenuConfig config) {
        Map<String, WorldTypes> worlds = new LinkedHashMap<>();
        for (Map.Entry<String, WorldEntry> e : worldManager.getRegistry().all().entrySet()) {
            worlds.put(e.getKey(), e.getValue().getType());
            // Only register the node for worlds that can actually appear in the menu; the excluded
            // nether/end children never reach the permission check, so registering them would just
            // pollute the global permission set.
            if (!isDimensionChild(e.getKey())) {
                registerWorldPermission(e.getKey());
            }
        }
        List<WorldMenuEntry> entries = buildEntries(
                worlds,
                config,
                creativeWorldService.settings(),
                perm -> player.hasPermission(perm),
                name -> Bukkit.getWorld(name) != null);
        return new WorldMenu(config.title(), entries);
    }

    /**
     * Pure content builder: from the registry's {@code name -> type} map, produce the ordered,
     * permission-filtered menu entries. Excludes nether/end dimension children and config-hidden
     * worlds, keeps only loaded worlds the player may teleport to, resolves each icon, and orders by
     * config order then alphabetically. Server-free and unit-tested.
     */
    public static List<WorldMenuEntry> buildEntries(Map<String, WorldTypes> worlds,
                                                    MenuConfig config,
                                                    CreativeWorldService.CreativeSettings creative,
                                                    Predicate<String> hasPermission,
                                                    Predicate<String> isLoaded) {
        List<WorldMenuEntry> entries = new ArrayList<>();
        for (Map.Entry<String, WorldTypes> e : worlds.entrySet()) {
            String name = e.getKey();
            if (isDimensionChild(name)) {
                continue;
            }
            if (!config.isVisible(name)) {
                continue;
            }
            if (!isLoaded.test(name)) {
                continue;
            }
            String permission = worldPermission(name);
            if (!hasPermission.test(permission)) {
                continue;
            }
            String icon = resolveIcon(name, e.getValue(), config, creative);
            entries.add(new WorldMenuEntry(name, name, icon, permission));
        }
        entries.sort(Comparator
                .comparingInt((WorldMenuEntry entry) -> config.order(entry.worldName()))
                .thenComparing(entry -> entry.worldName().toLowerCase()));
        return entries;
    }

    private static boolean isDimensionChild(String name) {
        return name.endsWith(NETHER_SUFFIX) || name.endsWith(END_SUFFIX);
    }

    private static String resolveIcon(String name, WorldTypes type, MenuConfig config,
                                      CreativeWorldService.CreativeSettings creative) {
        String override = config.iconOverride(name);
        if (override != null) {
            return override;
        }
        if (creative.enabled() && creative.worldName().equals(name)) {
            return creative.icon();
        }
        if (type == null) {
            return ICON_FALLBACK;
        }
        return switch (type) {
            case SKYBLOCK_CLASSIC -> ICON_SKYBLOCK;
            case FLAT -> ICON_FLAT;
            case SKYBLOCK_ISLAND -> ICON_ISLAND;
            case MANDELBROT -> ICON_MANDELBROT;
            case NORMAL -> ICON_NORMAL;
        };
    }

    /**
     * Register the per-world menu permission with {@code default: true} if it is not already known,
     * so a non-op player sees the world by default (an undeclared node would default to op and hide
     * every world). An admin can still revoke {@code worldcrud.menu.world.<name>} for a player/group.
     */
    private void registerWorldPermission(String worldName) {
        String node = worldPermission(worldName);
        if (Bukkit.getPluginManager().getPermission(node) == null) {
            Bukkit.getPluginManager().addPermission(new Permission(node, PermissionDefault.TRUE));
        }
    }

    private MenuRenderer rendererFor(Player player) {
        if (bridge.isAvailable() && bridge.isBedrock(player.getUniqueId()) && bedrockRenderer != null) {
            return bedrockRenderer;
        }
        return chestRenderer;
    }

    // ------------------------------------------------------------------ selection

    @Override
    public void select(Player player, WorldMenuEntry entry) {
        // Re-check the per-world permission at activation: the rendered list and live permissions can
        // diverge (a stale Bedrock form answered after a permission change), so nothing shown is
        // trusted here.
        if (entry.permission() != null && !player.hasPermission(entry.permission())) {
            plugin.sendMessage(player, "You can no longer travel to that world.", NamedTextColor.RED);
            return;
        }
        if (worldManager.teleportToWorld(player, entry.worldName())) {
            plugin.sendMessage(player, "Teleported to " + entry.worldName() + ".", NamedTextColor.GREEN);
        } else {
            plugin.sendMessage(player, "Could not teleport to " + entry.worldName() + ".", NamedTextColor.RED);
        }
    }
}
