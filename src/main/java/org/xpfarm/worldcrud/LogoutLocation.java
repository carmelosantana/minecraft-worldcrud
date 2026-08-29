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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * An immutable, server-free record of where a player logged out: a world name plus an
 * exact position (x/y/z, yaw/pitch). This is what sticky-logout persists per UUID and
 * restores on join.
 *
 * <p>The type is deliberately Bukkit-free so serialization (the {@code playerdata.yml}
 * schema) and the world-rename transform can be unit-tested without a running server; the
 * bridge to a Bukkit {@code Location} lives in {@link PlayerDataManager}.
 *
 * <p>A {@linkplain #worldOnly(String) world-only} instance ({@link #hasCoords()} false)
 * represents a best-effort read of the pre-Task-7 {@code last-worlds.<uuid>: <world>}
 * schema, which stored no coordinates; such an entry is restored to the world's spawn.
 */
public final class LogoutLocation {

    private final String world;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private final boolean hasCoords;

    /**
     * A full logout location with exact coordinates.
     *
     * @param world the world name (non-null)
     */
    public LogoutLocation(String world, double x, double y, double z, float yaw, float pitch) {
        this(world, x, y, z, yaw, pitch, true);
    }

    private LogoutLocation(String world, double x, double y, double z, float yaw, float pitch, boolean hasCoords) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.hasCoords = hasCoords;
    }

    /**
     * A coordinate-less entry naming only a world; restored to that world's spawn. Used
     * for best-effort reads of the legacy {@code last-worlds} schema.
     *
     * @param world the world name (non-null)
     */
    public static LogoutLocation worldOnly(String world) {
        return new LogoutLocation(world, 0, 0, 0, 0f, 0f, false);
    }

    public String getWorld() {
        return world;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    /** True when exact coordinates are stored; false for a legacy world-only entry. */
    public boolean hasCoords() {
        return hasCoords;
    }

    /**
     * A copy with the world name replaced, preserving the coordinates and the
     * world-only/full flag. Used by the world-rename migration.
     */
    public LogoutLocation withWorld(String newWorld) {
        return new LogoutLocation(newWorld, x, y, z, yaw, pitch, hasCoords);
    }

    /**
     * Serialize to a plain map for {@code playerdata.yml}. A full location writes
     * {@code world,x,y,z,yaw,pitch}; a world-only entry writes just {@code world} so it
     * round-trips back to {@link #hasCoords()} false.
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", world);
        if (hasCoords) {
            map.put("x", x);
            map.put("y", y);
            map.put("z", z);
            map.put("yaw", (double) yaw);
            map.put("pitch", (double) pitch);
        }
        return map;
    }

    /**
     * Deserialize from a {@code playerdata.yml} map, tolerating the {@code Integer}s
     * SnakeYAML produces for whole numbers. Returns {@code null} for a null map or a map
     * without a {@code world}. A map with no coordinate keys yields a world-only entry.
     */
    public static LogoutLocation fromMap(Map<?, ?> map) {
        if (map == null) {
            return null;
        }
        Object worldValue = map.get("world");
        if (!(worldValue instanceof String worldName) || worldName.isEmpty()) {
            return null;
        }
        if (map.get("x") == null || map.get("y") == null || map.get("z") == null) {
            return worldOnly(worldName);
        }
        double x = toDouble(map.get("x"));
        double y = toDouble(map.get("y"));
        double z = toDouble(map.get("z"));
        float yaw = (float) toDouble(map.get("yaw"));
        float pitch = (float) toDouble(map.get("pitch"));
        return new LogoutLocation(worldName, x, y, z, yaw, pitch);
    }

    private static double toDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }

    /**
     * Rewrite every entry whose world equals {@code oldName} so it points at
     * {@code newName}, preserving coordinates. A no-op when the names are equal or null.
     *
     * @return the number of entries rewritten
     */
    public static int renameReferences(Map<UUID, LogoutLocation> store, String oldName, String newName) {
        if (store == null || oldName == null || newName == null || oldName.equals(newName)) {
            return 0;
        }
        int changed = 0;
        for (Map.Entry<UUID, LogoutLocation> entry : store.entrySet()) {
            LogoutLocation current = entry.getValue();
            if (current != null && oldName.equals(current.getWorld())) {
                entry.setValue(current.withWorld(newName));
                changed++;
            }
        }
        return changed;
    }
}
