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
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.xpfarm.worldcrud.menu.MenuConfig;
import org.xpfarm.worldcrud.render.MenuText;

/**
 * Builds the physical menu-opener item (default a compass), stamps it with a persistent tag, and
 * detects that tag — mirroring pizza's kid-safe menu item.
 *
 * <p>Identity keys off the PDC tag {@code worldcrud:menu_item}, never the material or display name,
 * so a renamed item — or an unrelated compass — can neither break detection nor forge an opener. An
 * unresolvable configured material makes {@link #create} return {@code null}; the listener treats
 * that as "feature unavailable" and gives nothing. Only {@link #resolveMaterial} is unit-tested (it
 * needs no server); the ItemStack/PDC paths are runtime-verified.
 */
public final class MenuItemService {

    private static final byte TAG_VALUE = (byte) 1;

    private final NamespacedKey key;

    public MenuItemService(Plugin plugin) {
        this.key = new NamespacedKey(Objects.requireNonNull(plugin, "plugin"), "menu_item");
    }

    /**
     * Resolve a configured material string to a {@link Material}; empty if unknown or air. Checks the
     * air variants by enum identity rather than {@code isAir()}, which resolves a block registry
     * entry lazily and throws outside a running server — keeping this method server-free and
     * unit-testable.
     */
    public static Optional<Material> resolveMaterial(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        Material material = Material.matchMaterial(name.trim());
        if (material == null
                || material == Material.AIR
                || material == Material.CAVE_AIR
                || material == Material.VOID_AIR) {
            return Optional.empty();
        }
        return Optional.of(material);
    }

    /** A 1-count stack of the spec's material, named per the spec, carrying the PDC tag; {@code null}
     * if the material does not resolve. */
    public ItemStack create(MenuConfig.MenuItemSpec spec) {
        Objects.requireNonNull(spec, "spec");
        Optional<Material> material = resolveMaterial(spec.material());
        if (material.isEmpty()) {
            return null;
        }
        ItemStack item = new ItemStack(material.get(), 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        meta.displayName(MenuText.java(spec.name()));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, TAG_VALUE);
        item.setItemMeta(meta);
        return item;
    }

    /** True iff {@code item} carries the menu-item PDC tag. */
    public boolean isMenuItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        return pdc.has(key, PersistentDataType.BYTE);
    }

    /**
     * True iff any slot of {@code player}'s inventory holds a tagged menu item. Checks
     * {@code getContents()} (main + hotbar) plus the off-hand explicitly, since {@code getContents()}
     * excludes it.
     */
    public boolean hasMenuItem(Player player) {
        Objects.requireNonNull(player, "player");
        for (ItemStack item : player.getInventory().getContents()) {
            if (isMenuItem(item)) {
                return true;
            }
        }
        return isMenuItem(player.getInventory().getItemInOffHand());
    }
}
