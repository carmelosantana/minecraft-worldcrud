/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.xpfarm.worldcrud.menu.WorldMenu;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;

/**
 * Renders a {@link WorldMenu} as a paged chest for a Java player, following the ticket's layout: up
 * to {@value #PAGE_SIZE} world buttons in the top five rows and a navigation row (previous · close ·
 * next) along the bottom. Clicking a world teleports and closes; the nav buttons page or close.
 *
 * <p>Click safety mirrors the sibling pizza plugin: the event is cancelled before anything else once
 * it is established the click belongs to this player's tracked menu, so a child can never drag a
 * button item out into their real inventory. State is keyed by {@link UUID} and cleared on close and
 * on quit. The pure slot arithmetic ({@link #pageCount}, {@link #pageSlice}) is extracted so it is
 * unit-testable without a server.
 */
public final class ChestMenuRenderer implements MenuRenderer, Listener {

    static final int PAGE_SIZE = 45; // top five rows
    private static final int SIZE = 54; // six rows
    private static final int PREV_SLOT = 45;
    private static final int CLOSE_SLOT = 49;
    private static final int NEXT_SLOT = 53;

    private final Plugin plugin;
    private final WorldSelectionSink sink;
    private final Map<UUID, OpenMenu> openMenus = new HashMap<>();

    public ChestMenuRenderer(Plugin plugin, WorldSelectionSink sink) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sink = Objects.requireNonNull(sink, "sink");
    }

    @Override
    public void open(Player player, WorldMenu menu) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menu, "menu");
        render(player, menu, 0);
    }

    private void render(Player player, WorldMenu menu, int page) {
        int pages = pageCount(menu.entries().size());
        int clamped = Math.max(0, Math.min(page, pages - 1));
        List<WorldMenuEntry> slice = pageSlice(menu.entries(), clamped);

        Inventory inventory = Bukkit.createInventory(null, SIZE, MenuText.java(menu.title()));
        for (int i = 0; i < slice.size(); i++) {
            inventory.setItem(i, itemFor(slice.get(i)));
        }
        if (clamped > 0) {
            inventory.setItem(PREV_SLOT, navItem(Material.ARROW, "Previous"));
        }
        inventory.setItem(CLOSE_SLOT, navItem(Material.BARRIER, "Close"));
        if (clamped < pages - 1) {
            inventory.setItem(NEXT_SLOT, navItem(Material.ARROW, "Next"));
        }

        openMenus.put(player.getUniqueId(), new OpenMenu(menu, clamped, slice, inventory));
        player.openInventory(inventory);
    }

    /** Number of {@value #PAGE_SIZE}-button pages needed for {@code total} entries (at least one). */
    static int pageCount(int total) {
        if (total <= 0) {
            return 1;
        }
        return (total + PAGE_SIZE - 1) / PAGE_SIZE;
    }

    /** The entries shown on {@code page} (zero-based), a sublist of at most {@value #PAGE_SIZE}. */
    static List<WorldMenuEntry> pageSlice(List<WorldMenuEntry> entries, int page) {
        int from = page * PAGE_SIZE;
        if (from >= entries.size()) {
            return List.of();
        }
        int to = Math.min(entries.size(), from + PAGE_SIZE);
        return new ArrayList<>(entries.subList(from, to));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        OpenMenu state = openMenus.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        if (!state.inventory().equals(event.getView().getTopInventory())) {
            return;
        }

        // Cancelled first: without this a child can shift-click/drag a button out into their real
        // inventory, where it becomes a droppable item.
        event.setCancelled(true);

        Inventory clicked = event.getClickedInventory();
        if (clicked == null || !clicked.equals(state.inventory())) {
            return; // clicked their own inventory or outside the window
        }

        int slot = event.getSlot();
        if (slot == CLOSE_SLOT) {
            player.closeInventory();
            return;
        }
        if (slot == PREV_SLOT && state.page() > 0) {
            render(player, state.menu(), state.page() - 1);
            return;
        }
        if (slot == NEXT_SLOT && state.page() < pageCount(state.menu().entries().size()) - 1) {
            render(player, state.menu(), state.page() + 1);
            return;
        }
        List<WorldMenuEntry> slice = state.entries();
        if (slot >= 0 && slot < slice.size()) {
            player.closeInventory();
            sink.select(player, slice.get(slot));
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        OpenMenu state = openMenus.get(player.getUniqueId());
        if (state == null || !state.inventory().equals(event.getView().getTopInventory())) {
            return;
        }
        // Defense-in-depth: clicks are already cancelled (so the cursor can never pick up a button),
        // but cancel drags too in case a future change ever lets an item onto the cursor.
        if (event.getRawSlots().stream().anyMatch(slot -> slot < state.inventory().getSize())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        UUID id = player.getUniqueId();
        OpenMenu state = openMenus.get(id);
        if (state != null && state.inventory().equals(event.getInventory())) {
            openMenus.remove(id);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        openMenus.remove(event.getPlayer().getUniqueId());
    }

    private ItemStack itemFor(WorldMenuEntry entry) {
        ItemStack item = new ItemStack(materialFor(entry));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MenuText.java(entry.label()).colorIfAbsent(NamedTextColor.WHITE));
            World world = Bukkit.getWorld(entry.worldName());
            int online = world != null ? world.getPlayers().size() : 0;
            meta.lore(List.of(Component.text(online + " online", NamedTextColor.GRAY)));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack navItem(Material material, String label) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(label, NamedTextColor.YELLOW));
            item.setItemMeta(meta);
        }
        return item;
    }

    private Material materialFor(WorldMenuEntry entry) {
        String name = entry.icon();
        if (name == null || name.isBlank()) {
            return Material.GRASS_BLOCK;
        }
        Material material = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
        if (material == null || !material.isItem()) {
            plugin.getLogger().warning("world menu entry '" + entry.worldName()
                    + "' has an unusable icon '" + name + "'; using a default");
            return Material.GRASS_BLOCK;
        }
        return material;
    }

    /** One player's open world menu: the menu, the current page, its rendered slice, and the exact
     * inventory instance handed out (to tell a stale entry apart from the live window). */
    private record OpenMenu(WorldMenu menu, int page, List<WorldMenuEntry> entries, Inventory inventory) {}
}
