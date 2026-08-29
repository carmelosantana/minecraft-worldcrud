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

import org.bukkit.Difficulty;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Persisted description of a single world in {@code worlds.yml}.
 *
 * <p>The class is a plain data holder: {@link #toMap()} and
 * {@link #fromMap(String, Map)} are pure (they never call Bukkit or touch a live
 * {@link World}), so they can be exercised by unit tests without a running server.
 * Enum-backed fields serialize by {@link Enum#name()} and parse back defensively —
 * an unknown value defaults or is skipped and logged, never crashing.
 */
public final class WorldEntry {

    private static final Logger LOGGER = Logger.getLogger(WorldEntry.class.getName());

    private final String name;
    private final WorldTypes type;
    private final World.Environment environment;
    private final String generator;   // null for NORMAL, "SKYBLOCK_CLASSIC" for classic skyblock
    private final int borderRadius;    // -1 = no border
    private final Spawn spawn;          // null = no override
    private final Difficulty difficulty; // null = leave world default
    private final boolean autoLoad;

    public WorldEntry(String name,
                      WorldTypes type,
                      World.Environment environment,
                      String generator,
                      int borderRadius,
                      Spawn spawn,
                      Difficulty difficulty,
                      boolean autoLoad) {
        this.name = name;
        this.type = type != null ? type : WorldTypes.NORMAL;
        this.environment = environment != null ? environment : World.Environment.NORMAL;
        this.generator = generator;
        this.borderRadius = borderRadius;
        this.spawn = spawn;
        this.difficulty = difficulty;
        this.autoLoad = autoLoad;
    }

    public String getName() { return name; }
    public WorldTypes getType() { return type; }
    public World.Environment getEnvironment() { return environment; }
    public String getGenerator() { return generator; }
    public int getBorderRadius() { return borderRadius; }
    public Spawn getSpawn() { return spawn; }
    public Difficulty getDifficulty() { return difficulty; }
    public boolean isAutoLoad() { return autoLoad; }

    /** Return a copy of this entry with {@code autoLoad} overridden. */
    public WorldEntry withAutoLoad(boolean value) {
        return new WorldEntry(name, type, environment, generator, borderRadius, spawn, difficulty, value);
    }

    /** Return a copy of this entry renamed. */
    public WorldEntry withName(String newName) {
        return new WorldEntry(newName, type, environment, generator, borderRadius, spawn, difficulty, autoLoad);
    }

    /** Return a copy of this entry with a new type/generator pair. */
    public WorldEntry withType(WorldTypes newType, String newGenerator) {
        return new WorldEntry(name, newType, environment, newGenerator, borderRadius, spawn, difficulty, autoLoad);
    }

    /** Return a copy of this entry with a new border radius ({@code -1} = none). */
    public WorldEntry withBorderRadius(int radius) {
        return new WorldEntry(name, type, environment, generator, radius, spawn, difficulty, autoLoad);
    }

    /** Return a copy of this entry with a new spawn override ({@code null} clears it). */
    public WorldEntry withSpawn(Spawn newSpawn) {
        return new WorldEntry(name, type, environment, generator, borderRadius, newSpawn, difficulty, autoLoad);
    }

    /** Return a copy of this entry with a new difficulty ({@code null} clears it). */
    public WorldEntry withDifficulty(Difficulty newDifficulty) {
        return new WorldEntry(name, type, environment, generator, borderRadius, spawn, newDifficulty, autoLoad);
    }

    /**
     * Serialize the entry body (everything except the world name, which is the map key
     * in {@code worlds.yml}) to a plain nested map. Pure — no Bukkit calls.
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type.name());
        map.put("environment", environment.name());
        map.put("generator", generator); // may be null; kept present per schema
        map.put("border-radius", borderRadius);
        if (spawn != null) {
            map.put("spawn", spawn.toMap());
        }
        if (difficulty != null) {
            map.put("difficulty", difficulty.name());
        }
        map.put("auto-load", autoLoad);
        return map;
    }

    /**
     * Rebuild a {@link WorldEntry} from its map form. Pure — no Bukkit calls.
     * Unknown enum strings default (type/environment) or are skipped (difficulty)
     * with a logged warning; missing keys fall back to schema defaults.
     */
    public static WorldEntry fromMap(String name, Map<String, Object> map) {
        WorldTypes type = parseType(name, map.get("type"));
        World.Environment environment = parseEnvironment(name, map.get("environment"));
        String generator = objToString(map.get("generator"));
        int borderRadius = objToInt(map.get("border-radius"), -1);
        Spawn spawn = Spawn.fromObject(map.get("spawn"));
        Difficulty difficulty = parseDifficulty(name, map.get("difficulty"));
        boolean autoLoad = objToBool(map.get("auto-load"), true);
        return new WorldEntry(name, type, environment, generator, borderRadius, spawn, difficulty, autoLoad);
    }

    private static WorldTypes parseType(String world, Object raw) {
        if (raw == null) {
            return WorldTypes.NORMAL;
        }
        try {
            return WorldTypes.valueOf(raw.toString().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            LOGGER.warning("worlds.yml: world '" + world + "' has unknown type '" + raw
                    + "'; defaulting to NORMAL");
            return WorldTypes.NORMAL;
        }
    }

    private static World.Environment parseEnvironment(String world, Object raw) {
        if (raw == null) {
            return World.Environment.NORMAL;
        }
        try {
            return World.Environment.valueOf(raw.toString().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            LOGGER.warning("worlds.yml: world '" + world + "' has unknown environment '" + raw
                    + "'; defaulting to NORMAL");
            return World.Environment.NORMAL;
        }
    }

    private static Difficulty parseDifficulty(String world, Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Difficulty.valueOf(raw.toString().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            LOGGER.warning("worlds.yml: world '" + world + "' has unknown difficulty '" + raw
                    + "'; leaving unset");
            return null;
        }
    }

    private static String objToString(Object o) {
        return o == null ? null : o.toString();
    }

    private static int objToInt(Object o, int fallback) {
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o != null) {
            try {
                return Integer.parseInt(o.toString().trim());
            } catch (NumberFormatException ignored) {
                // fall through to fallback
            }
        }
        return fallback;
    }

    private static boolean objToBool(Object o, boolean fallback) {
        if (o instanceof Boolean b) {
            return b;
        }
        if (o != null) {
            return Boolean.parseBoolean(o.toString().trim());
        }
        return fallback;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorldEntry that)) return false;
        return borderRadius == that.borderRadius
                && autoLoad == that.autoLoad
                && Objects.equals(name, that.name)
                && type == that.type
                && environment == that.environment
                && Objects.equals(generator, that.generator)
                && Objects.equals(spawn, that.spawn)
                && difficulty == that.difficulty;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, type, environment, generator, borderRadius, spawn, difficulty, autoLoad);
    }

    @Override
    public String toString() {
        return "WorldEntry{name=" + name + ", type=" + type + ", environment=" + environment
                + ", generator=" + generator + ", borderRadius=" + borderRadius
                + ", spawn=" + spawn + ", difficulty=" + difficulty + ", autoLoad=" + autoLoad + '}';
    }

    /**
     * Immutable spawn override. Pure map serialization; no Bukkit {@code Location} involved
     * so it stays unit-testable.
     */
    public static final class Spawn {
        private final double x;
        private final double y;
        private final double z;
        private final float yaw;
        private final float pitch;

        public Spawn(double x, double y, double z, float yaw, float pitch) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public double getX() { return x; }
        public double getY() { return y; }
        public double getZ() { return z; }
        public float getYaw() { return yaw; }
        public float getPitch() { return pitch; }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("x", x);
            map.put("y", y);
            map.put("z", z);
            map.put("yaw", (double) yaw);
            map.put("pitch", (double) pitch);
            return map;
        }

        /**
         * Build a {@link Spawn} from a nested map (as produced by {@link #toMap()}).
         * Returns {@code null} for a null/blank/malformed value. Pure — no Bukkit.
         */
        @SuppressWarnings("unchecked")
        public static Spawn fromObject(Object raw) {
            if (!(raw instanceof Map<?, ?> m)) {
                return null;
            }
            Map<String, Object> map = (Map<String, Object>) m;
            return new Spawn(
                    toDouble(map.get("x")),
                    toDouble(map.get("y")),
                    toDouble(map.get("z")),
                    (float) toDouble(map.get("yaw")),
                    (float) toDouble(map.get("pitch")));
        }

        private static double toDouble(Object o) {
            if (o instanceof Number n) {
                return n.doubleValue();
            }
            if (o != null) {
                try {
                    return Double.parseDouble(o.toString().trim());
                } catch (NumberFormatException ignored) {
                    // fall through
                }
            }
            return 0.0;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Spawn spawn)) return false;
            return Double.compare(spawn.x, x) == 0
                    && Double.compare(spawn.y, y) == 0
                    && Double.compare(spawn.z, z) == 0
                    && Float.compare(spawn.yaw, yaw) == 0
                    && Float.compare(spawn.pitch, pitch) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y, z, yaw, pitch);
        }

        @Override
        public String toString() {
            return "Spawn{x=" + x + ", y=" + y + ", z=" + z + ", yaw=" + yaw + ", pitch=" + pitch + '}';
        }
    }
}
