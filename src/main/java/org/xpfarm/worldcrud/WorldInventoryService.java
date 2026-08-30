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

import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Per-profile inventory storage — the anti-dupe subsystem behind the shared creative world.
 *
 * <p>Every player has, per profile, a stored copy of their storage/armor/off-hand/ender-chest
 * contents. Entering the creative world {@linkplain #swapProfiles swaps} the player from the
 * {@code survival} profile to the {@code creative} one; leaving swaps back. Because a creative
 * player can spawn unlimited items, their inventory must never be written back into the survival
 * profile Minecraft persists — otherwise creative items leak into survival and break the economy.
 *
 * <p>The {@code survival} profile is a transient holding pen: it is written when the player enters
 * creative and read back when they leave (or quit), so vanilla always saves their real survival
 * inventory. The {@code creative} profile persists across sessions so a builder returns to their
 * kit. Both live in {@code inventories.yml} (write-through) so a crash mid-visit is recoverable.
 *
 * <p>The item (de)serialization touches Bukkit's ItemStack registry and so is runtime-verified at
 * gate 7a; only {@link #parseGameMode} is server-free and unit-tested. Every file/inventory op is
 * wrapped so a corrupt store can never crash a join, quit, or world change.
 */
public final class WorldInventoryService {

    /** Profile holding the player's ordinary (survival/adventure/etc.) inventory. */
    public static final String PROFILE_SURVIVAL = "survival";
    /** Profile holding the player's creative-world inventory. */
    public static final String PROFILE_CREATIVE = "creative";

    private static final String PLAYERS_KEY = "players";
    private static final String PRIOR_GAMEMODE_KEY = "prior-gamemode";
    private static final String ACTIVE_PROFILE_KEY = "active-profile";

    private final WorldCRUDPlugin plugin;
    private final File file;
    private YamlConfiguration yaml;

    public WorldInventoryService(WorldCRUDPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "inventories.yml");
        load();
    }

    private void load() {
        if (file.exists()) {
            yaml = YamlConfiguration.loadConfiguration(file);
        } else {
            yaml = new YamlConfiguration();
        }
    }

    private void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to write inventories.yml", e);
        }
    }

    // ------------------------------------------------------------------ live-profile tracking

    /**
     * The profile whose items are currently live in {@code player}; defaults to survival. Persisted
     * write-through (not in-memory) so it survives a {@code /reload} and a crash — the quit and join
     * handlers rely on it to decide whether the live inventory is creative content that must not be
     * saved as survival, and an in-memory-only flag would be lost exactly when it matters.
     */
    public String currentProfile(UUID player) {
        return yaml.getString(base(player) + "." + ACTIVE_PROFILE_KEY, PROFILE_SURVIVAL);
    }

    /** Persist which profile is currently live in {@code player} (write-through). */
    public void setCurrentProfile(UUID player, String profile) {
        yaml.set(base(player) + "." + ACTIVE_PROFILE_KEY, profile);
        save();
    }

    /**
     * Decide what a join handler must do to reconcile a player's live inventory with the world they
     * spawned into, given the persisted active profile. Pure and server-free so it is unit-tested —
     * the anti-dupe correctness lives here. The live inventory is trusted to match {@code
     * activeProfile}; the world says where they are:
     * <ul>
     *   <li>in creative + already creative → keep (crash/reload recovery: do NOT re-capture, which
     *       would clobber the stored survival profile with creative items);</li>
     *   <li>in creative + survival → a fresh entry: capture survival, swap to creative;</li>
     *   <li>not in creative + creative → restore survival without capturing (their live inventory is
     *       creative content that must never persist as survival);</li>
     *   <li>not in creative + survival → nothing to do.</li>
     * </ul>
     */
    public static JoinReconcile reconcileJoin(boolean inCreativeWorld, String activeProfile) {
        boolean activeCreative = PROFILE_CREATIVE.equals(activeProfile);
        if (inCreativeWorld) {
            return activeCreative ? JoinReconcile.KEEP_CREATIVE : JoinReconcile.ENTER_CREATIVE;
        }
        return activeCreative ? JoinReconcile.RESTORE_SURVIVAL : JoinReconcile.KEEP_SURVIVAL;
    }

    /** The action a join handler must take, per {@link #reconcileJoin}. */
    public enum JoinReconcile {
        /** Fresh entry into creative: capture survival, apply creative, force CREATIVE. */
        ENTER_CREATIVE,
        /** Already creative (recovery): keep the live creative inventory, just ensure CREATIVE. */
        KEEP_CREATIVE,
        /** Marked creative but not in the creative world: restore survival without capturing. */
        RESTORE_SURVIVAL,
        /** Ordinary survival join: nothing to swap. */
        KEEP_SURVIVAL
    }

    // ------------------------------------------------------------------ swap

    /**
     * Move {@code player}'s live inventory from {@code fromProfile} into storage and load
     * {@code toProfile} into the player. If {@code toProfile} has nothing stored, the player is
     * given an empty inventory (a fresh creative kit, or a cleared survival slate). Persists.
     */
    public void swapProfiles(Player player, String fromProfile, String toProfile) {
        capture(player, fromProfile);
        apply(player, toProfile);
        setCurrentProfile(player.getUniqueId(), toProfile);
    }

    /**
     * Serialize {@code player}'s current storage/armor/off-hand/ender contents into
     * {@code profile}'s store and persist. Never throws out of an event handler.
     */
    public void capture(Player player, String profile) {
        try {
            PlayerInventory inv = player.getInventory();
            String base = base(player.getUniqueId(), profile);
            yaml.set(base + ".storage", toList(inv.getStorageContents()));
            yaml.set(base + ".armor", toList(inv.getArmorContents()));
            yaml.set(base + ".offhand", inv.getItemInOffHand());
            yaml.set(base + ".ender", toList(player.getEnderChest().getContents()));
            save();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Failed to capture " + profile + " inventory for " + player.getName(), e);
        }
    }

    /**
     * Replace {@code player}'s live storage/armor/off-hand/ender contents with {@code profile}'s
     * stored copy, or clear them entirely when nothing is stored (a first visit). Never throws.
     */
    public void apply(Player player, String profile) {
        try {
            PlayerInventory inv = player.getInventory();
            ConfigurationSection section = yaml.getConfigurationSection(base(player.getUniqueId(), profile));
            if (section == null) {
                clear(player);
                return;
            }
            inv.setStorageContents(fromList(section.getList("storage"), 36));
            inv.setArmorContents(fromList(section.getList("armor"), 4));
            Object offhand = section.get("offhand");
            inv.setItemInOffHand(offhand instanceof ItemStack item ? item : null);
            player.getEnderChest().setContents(fromList(section.getList("ender"), 27));
            player.updateInventory();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Failed to apply " + profile + " inventory for " + player.getName()
                            + "; clearing to avoid leaking items", e);
            clear(player);
        }
    }

    private void clear(Player player) {
        PlayerInventory inv = player.getInventory();
        inv.setStorageContents(new ItemStack[36]);
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInOffHand(null);
        player.getEnderChest().setContents(new ItemStack[27]);
        player.updateInventory();
    }

    // ------------------------------------------------------------------ prior gamemode

    /** Remember the gamemode {@code player} held before entering creative, so it can be restored. */
    public void setPriorGameMode(UUID player, GameMode mode) {
        yaml.set(base(player) + "." + PRIOR_GAMEMODE_KEY, mode.name());
        save();
    }

    /**
     * Read and clear the stored prior gamemode for {@code player}. Empty when none was stored or the
     * stored value is unparseable.
     */
    public Optional<GameMode> takePriorGameMode(UUID player) {
        String raw = yaml.getString(base(player) + "." + PRIOR_GAMEMODE_KEY);
        yaml.set(base(player) + "." + PRIOR_GAMEMODE_KEY, null);
        save();
        return parseGameMode(raw);
    }

    /**
     * Parse a gamemode name (case-insensitive, trimmed) into a {@link GameMode}. Null/blank/unknown
     * yield {@link Optional#empty()}. Pure and server-free.
     */
    public static Optional<GameMode> parseGameMode(String name) {
        if (name == null || name.trim().isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(GameMode.valueOf(name.trim().toUpperCase()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String base(UUID player) {
        return PLAYERS_KEY + "." + player;
    }

    private static String base(UUID player, String profile) {
        return PLAYERS_KEY + "." + player + ".profiles." + profile;
    }

    private static List<ItemStack> toList(ItemStack[] items) {
        List<ItemStack> list = new ArrayList<>(items.length);
        for (ItemStack item : items) {
            list.add(item); // nulls preserved as empty slots
        }
        return list;
    }

    private static ItemStack[] fromList(List<?> list, int size) {
        ItemStack[] items = new ItemStack[size];
        if (list == null) {
            return items;
        }
        for (int i = 0; i < list.size() && i < size; i++) {
            Object value = list.get(i);
            items[i] = value instanceof ItemStack item ? item : null;
        }
        return items;
    }
}
