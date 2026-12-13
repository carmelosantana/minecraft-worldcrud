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

import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.xpfarm.worldcrud.MenuService;
import org.xpfarm.worldcrud.menu.MenuConfig;

/**
 * The self-healing hooks for the physical menu-opener item, mirroring pizza's kid-safe pattern.
 * Reads its live {@link MenuConfig.MenuItemSpec} on every event, so a {@code /worldcrud reload} that
 * changes the material, name, slot, or enabled flag takes effect on the next join or interaction.
 *
 * <ul>
 *   <li><b>Give on join</b> — if enabled, the player has {@code worldcrud.menu}, and they hold no
 *       tagged item, give one into the configured hotbar slot (or the first free slot).
 *   <li><b>Right-click to open</b> — a right-click with the tagged item cancels the interaction (so a
 *       clock/compass is not consumed or used) and opens the world menu.
 *   <li><b>Can't drop</b> — dropping a tagged item is cancelled.
 *   <li><b>Survives death</b> — tagged items are stripped from death drops and one is restored on
 *       respawn, one tick later once the respawn inventory settles.
 * </ul>
 */
public final class MenuItemListener implements Listener {

    private final Plugin plugin;
    private final MenuService menuService;
    private final MenuItemService items;

    public MenuItemListener(Plugin plugin, MenuService menuService, MenuItemService items) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.menuService = Objects.requireNonNull(menuService, "menuService");
        this.items = Objects.requireNonNull(items, "items");
    }

    private MenuConfig.MenuItemSpec spec() {
        return menuService.menuConfig().item();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        giveIfMissing(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        // Respawn inventory is not settled inside the event; heal one tick later.
        plugin.getServer().getScheduler().runTask(plugin, () -> giveIfMissing(player));
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        // Give the opener in the new world too, so a player who crosses into the creative world (which
        // has its own inventory, empty on first visit) still has a way back. Runs one tick later so it
        // lands after the creative inventory swap on the MONITOR-priority world-change handler.
        plugin.getServer().getScheduler().runTask(plugin, () -> giveIfMissing(player));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (!spec().enabled()) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return; // ignore the off-hand fire of the same right-click
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!items.isMenuItem(event.getItem())) {
            return;
        }
        event.setCancelled(true); // prevents consuming/using the item or placing a block
        // open() rechecks worldcrud.menu on every use: the item stays in the inventory after the
        // node is revoked, so holding it must not be enough.
        menuService.open(event.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (!spec().enabled()) {
            return;
        }
        if (items.isMenuItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!spec().enabled()) {
            return;
        }
        event.getDrops().removeIf(items::isMenuItem);
    }

    private void giveIfMissing(Player player) {
        MenuConfig.MenuItemSpec spec = spec();
        if (!spec.enabled()
                || !player.hasPermission(MenuService.USE_PERMISSION)
                || items.hasMenuItem(player)) {
            return;
        }
        ItemStack item = items.create(spec);
        if (item == null) {
            return; // material did not resolve; feature unavailable
        }
        int slot = spec.slot();
        ItemStack existing = player.getInventory().getItem(slot);
        if (existing == null || existing.getType().isAir()) {
            player.getInventory().setItem(slot, item);
        } else {
            player.getInventory().addItem(item);
        }
    }
}
