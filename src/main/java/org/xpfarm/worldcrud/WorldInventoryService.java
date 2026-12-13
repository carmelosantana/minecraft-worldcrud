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
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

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
 * kit. Both live in {@code inventories.yml} so a crash mid-visit is recoverable.
 *
 * <p><b>Transactional swaps.</b> A swap first decodes and validates the profile it is about to
 * load, then writes the captured profile and the new active-profile marker to a copy of the store
 * and persists that copy atomically ({@link AtomicFiles#write}: temp file, fsync, atomic move).
 * Only after that durable save does it touch the live inventory. Any failure (disk full, corrupt
 * profile) returns {@code false} with the player's live inventory and the on-disk store unchanged.
 * A store that cannot be parsed at startup is quarantined to {@code inventories.yml.corrupt-<ts>}
 * rather than silently replaced; a corrupt single profile is copied aside the same way and never
 * cleared.
 *
 * <p>The item (de)serialization touches Bukkit's ItemStack registry and so is runtime-verified at
 * gate 7a; the decode validation, load/quarantine and atomic write are server-free and unit-tested.
 */
public final class WorldInventoryService {

    /** Profile holding the player's ordinary (survival/adventure/etc.) inventory. */
    public static final String PROFILE_SURVIVAL = "survival";
    /** Profile holding the player's creative-world inventory. */
    public static final String PROFILE_CREATIVE = "creative";

    private static final String PLAYERS_KEY = "players";
    private static final String PRIOR_GAMEMODE_KEY = "prior-gamemode";
    private static final String ACTIVE_PROFILE_KEY = "active-profile";

    static final int STORAGE_SLOTS = 36;
    static final int ARMOR_SLOTS = 4;
    static final int ENDER_SLOTS = 27;

    private final WorldCRUDPlugin plugin;
    private final File file;
    private YamlConfiguration yaml;
    /** True when the store on disk could not be read NOR moved aside: never overwrite it. */
    private boolean storeLocked;

    public WorldInventoryService(WorldCRUDPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "inventories.yml");
        LoadResult loaded = loadOrQuarantine(file, plugin.getLogger(), Instant.now());
        this.yaml = loaded.yaml();
        this.storeLocked = loaded.locked();
    }

    /** Outcome of {@link #loadOrQuarantine}: the live store, and whether writes must be refused. */
    record LoadResult(YamlConfiguration yaml, boolean locked) {
    }

    /**
     * Load {@code file}, or start empty when it does not exist. A file that cannot be read or
     * parsed is moved aside to {@code <name>.corrupt-<ts>} (logged SEVERE) so the next save cannot
     * destroy it; if even that move fails the store is returned {@code locked}, and every write is
     * refused until an operator fixes the file. Server-free and unit-tested.
     */
    static LoadResult loadOrQuarantine(File file, Logger logger, Instant now) {
        YamlConfiguration loaded = new YamlConfiguration();
        if (!file.exists()) {
            return new LoadResult(loaded, false);
        }
        try {
            loaded.load(file);
            return new LoadResult(loaded, false);
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            try {
                Path moved = AtomicFiles.quarantine(file.toPath(), now);
                logger.log(Level.SEVERE, "inventories.yml could not be read; moved it to " + moved
                        + " for manual recovery and started an empty store", e);
                return new LoadResult(new YamlConfiguration(), false);
            } catch (IOException moveFailure) {
                logger.log(Level.SEVERE, "inventories.yml could not be read and could not be moved "
                        + "aside; creative inventory swaps are disabled until it is fixed", e);
                return new LoadResult(new YamlConfiguration(), true);
            }
        }
    }

    /**
     * Apply {@code mutation} to a copy of the store, persist the copy atomically, and only then
     * make it the live store. Returns {@code false} (store unchanged in memory and on disk) on any
     * failure.
     */
    private boolean commit(Consumer<YamlConfiguration> mutation) {
        if (storeLocked) {
            plugin.getLogger().severe("Refusing to write inventories.yml: the existing file could "
                    + "not be read or quarantined at startup.");
            return false;
        }
        try {
            YamlConfiguration next = new YamlConfiguration();
            next.loadFromString(yaml.saveToString());
            mutation.accept(next);
            AtomicFiles.write(file.toPath(), next.saveToString());
            yaml = next;
            return true;
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to write inventories.yml; no change applied", e);
            return false;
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

    /** Persist which profile is currently live in {@code player}. Returns whether it was saved. */
    public boolean setCurrentProfile(UUID player, String profile) {
        return commit(next -> next.set(base(player) + "." + ACTIVE_PROFILE_KEY, profile));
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
     * {@code toProfile} into the player (an empty inventory when nothing is stored). Equivalent to
     * {@link #swapProfiles(Player, String, String, GameMode)} with no prior gamemode to record.
     */
    public boolean swapProfiles(Player player, String fromProfile, String toProfile) {
        return swapProfiles(player, fromProfile, toProfile, null);
    }

    /**
     * Transactional swap: decode and validate {@code toProfile}, durably save the captured
     * {@code fromProfile}, the new active-profile marker and (when non-null) {@code priorGameMode}
     * in one atomic write, and only then replace the live inventory. Returns {@code false} with the
     * live inventory and the store untouched if any step before the live change fails.
     */
    public boolean swapProfiles(Player player, String fromProfile, String toProfile, GameMode priorGameMode) {
        return transition(player, fromProfile, toProfile, priorGameMode);
    }

    /**
     * Load {@code profile} into {@code player} WITHOUT capturing the live inventory (it is
     * untrusted, e.g. stale creative content after a crash), and mark {@code profile} active.
     * Same durability contract as {@link #swapProfiles}.
     */
    public boolean restoreProfile(Player player, String profile) {
        return transition(player, null, profile, null);
    }

    private boolean transition(Player player, String captureProfile, String toProfile, GameMode prior) {
        UUID id = player.getUniqueId();
        ProfileContents target;
        try {
            target = readProfile(yaml.getConfigurationSection(base(id, toProfile)));
        } catch (CorruptProfileException e) {
            Path copy = null;
            try {
                copy = AtomicFiles.quarantineCopy(file.toPath(), Instant.now());
            } catch (IOException ignored) {
                // Best effort: the original file is never modified on this path anyway.
            }
            plugin.getLogger().severe("Stored " + toProfile + " inventory for " + player.getName()
                    + " is corrupt (" + e.getMessage() + "); leaving the live inventory untouched"
                    + (copy != null ? ". Copy of the store saved to " + copy : ""));
            return false;
        }

        ProfileContents live;
        try {
            live = captureProfile != null ? ProfileContents.of(player) : null;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to read live inventory of " + player.getName(), e);
            return false;
        }

        boolean saved = commit(next -> {
            if (live != null) {
                live.writeTo(next, base(id, captureProfile));
            }
            if (prior != null) {
                next.set(base(id) + "." + PRIOR_GAMEMODE_KEY, prior.name());
            }
            next.set(base(id) + "." + ACTIVE_PROFILE_KEY, toProfile);
        });
        if (!saved) {
            plugin.getLogger().severe("Could not save inventories for " + player.getName()
                    + "; live inventory left unchanged (" + currentProfile(id) + ").");
            return false;
        }

        try {
            target.applyTo(player);
        } catch (RuntimeException e) {
            // The previous contents are already durably stored, so nothing is lost.
            plugin.getLogger().log(Level.SEVERE, "Saved inventories for " + player.getName()
                    + " but failed to load the " + toProfile + " inventory into the player", e);
        }
        return true;
    }

    /**
     * Decode a stored profile section, or the empty profile when {@code section} is {@code null}
     * (a first visit). Throws {@link CorruptProfileException} for anything that is not a list of
     * items / an item where one is expected, so a bad entry is never silently dropped.
     */
    static ProfileContents readProfile(ConfigurationSection section) throws CorruptProfileException {
        if (section == null) {
            return ProfileContents.empty();
        }
        Object offhand = section.get("offhand");
        if (offhand != null && !(offhand instanceof ItemStack)) {
            throw new CorruptProfileException("offhand is not an item");
        }
        return new ProfileContents(
                decodeSlots(section.get("storage"), STORAGE_SLOTS, "storage"),
                decodeSlots(section.get("armor"), ARMOR_SLOTS, "armor"),
                (ItemStack) offhand,
                decodeSlots(section.get("ender"), ENDER_SLOTS, "ender"));
    }

    /**
     * Decode a stored slot list into an array of {@code size}. {@code null} (absent) is all-empty;
     * a non-list, an over-long list, or an element that is neither empty nor an item throws.
     * Server-free and unit-tested.
     */
    static ItemStack[] decodeSlots(Object raw, int size, String what) throws CorruptProfileException {
        ItemStack[] items = new ItemStack[size];
        if (raw == null) {
            return items;
        }
        if (!(raw instanceof List<?> list)) {
            throw new CorruptProfileException(what + " is not a list");
        }
        if (list.size() > size) {
            throw new CorruptProfileException(what + " has " + list.size() + " slots, expected at most " + size);
        }
        for (int i = 0; i < list.size(); i++) {
            Object value = list.get(i);
            if (value == null) {
                continue;
            }
            if (!(value instanceof ItemStack item)) {
                throw new CorruptProfileException(what + " slot " + i + " is not an item");
            }
            items[i] = item;
        }
        return items;
    }

    /** A stored profile could not be decoded. */
    static final class CorruptProfileException extends Exception {
        CorruptProfileException(String message) {
            super(message);
        }
    }

    /** One profile's contents, decoded and ready to write or apply. */
    record ProfileContents(ItemStack[] storage, ItemStack[] armor, ItemStack offhand, ItemStack[] ender) {

        static ProfileContents empty() {
            return new ProfileContents(new ItemStack[STORAGE_SLOTS], new ItemStack[ARMOR_SLOTS], null,
                    new ItemStack[ENDER_SLOTS]);
        }

        /** Snapshot (cloned stacks) of {@code player}'s live contents. */
        static ProfileContents of(Player player) {
            PlayerInventory inv = player.getInventory();
            return new ProfileContents(copy(inv.getStorageContents()), copy(inv.getArmorContents()),
                    clone(inv.getItemInOffHand()), copy(player.getEnderChest().getContents()));
        }

        void writeTo(YamlConfiguration yaml, String base) {
            yaml.set(base + ".storage", toList(storage));
            yaml.set(base + ".armor", toList(armor));
            yaml.set(base + ".offhand", offhand);
            yaml.set(base + ".ender", toList(ender));
        }

        void applyTo(Player player) {
            PlayerInventory inv = player.getInventory();
            inv.setStorageContents(storage);
            inv.setArmorContents(armor);
            inv.setItemInOffHand(offhand);
            player.getEnderChest().setContents(ender);
            player.updateInventory();
        }

        private static ItemStack[] copy(ItemStack[] items) {
            ItemStack[] out = new ItemStack[items.length];
            for (int i = 0; i < items.length; i++) {
                out[i] = clone(items[i]);
            }
            return out;
        }

        private static ItemStack clone(ItemStack item) {
            return item == null ? null : item.clone();
        }
    }

    // ------------------------------------------------------------------ prior gamemode

    /** Remember the gamemode {@code player} held before entering creative, so it can be restored. */
    public boolean setPriorGameMode(UUID player, GameMode mode) {
        return commit(next -> next.set(base(player) + "." + PRIOR_GAMEMODE_KEY, mode.name()));
    }

    /**
     * Read and clear the stored prior gamemode for {@code player}. Empty when none was stored or the
     * stored value is unparseable.
     */
    public Optional<GameMode> takePriorGameMode(UUID player) {
        String raw = yaml.getString(base(player) + "." + PRIOR_GAMEMODE_KEY);
        if (raw != null) {
            commit(next -> next.set(base(player) + "." + PRIOR_GAMEMODE_KEY, null));
        }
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
}
