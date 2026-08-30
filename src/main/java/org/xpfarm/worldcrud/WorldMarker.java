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

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A tiny per-world marker WorldCRUD writes into every world folder it <b>creates</b>, recording the
 * world's {@link WorldTypes type} and generator id. It lets {@code reconnect} auto-detect the real
 * type of a plugin-made world that became orphaned (e.g. a {@code SKYBLOCK_CLASSIC} world copied in
 * or dropped from the registry) instead of the admin having to remember it. Worlds with no marker —
 * external copies, or worlds created before marker-writing existed — fall back to an admin-supplied
 * type on {@code reconnect}.
 *
 * <p>The map surface ({@link #toMap()}, {@link #fromMap(Map)}) is pure and unit-tested;
 * {@link #read(File)} / {@link #write(File, Logger)} use only {@link YamlConfiguration} (server-free,
 * the same loader {@link WorldEntry} uses) and plain {@link File} I/O, so they are unit-testable
 * against a temp directory with no running server.
 */
public final class WorldMarker {

    /** Marker filename inside a world folder. Not a directory, so it never trips the folder scan. */
    public static final String FILE_NAME = "worldcrud-marker.yml";

    private static final String AUTHOR = "WorldCRUD";

    private final WorldTypes type;
    private final String generator; // null for NORMAL; "SKYBLOCK_CLASSIC" for classic skyblock

    public WorldMarker(WorldTypes type, String generator) {
        this.type = type != null ? type : WorldTypes.NORMAL;
        this.generator = generator;
    }

    public WorldTypes getType() {
        return type;
    }

    public String getGenerator() {
        return generator;
    }

    // ------------------------------------------------------------------ pure serialization

    /** Serialize to a plain map. Pure — no Bukkit, no I/O. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type.name());
        map.put("generator", generator); // may be null; kept present per schema
        map.put("created-by", AUTHOR);
        return map;
    }

    /**
     * Rebuild a marker from its map form. Pure and defensive: an unknown or absent {@code type}
     * defaults to {@link WorldTypes#NORMAL}; a blank generator is normalised to {@code null}.
     */
    public static WorldMarker fromMap(Map<String, Object> map) {
        Object rawType = map == null ? null : map.get("type");
        WorldTypes type = WorldTypes.parse(rawType == null ? null : rawType.toString())
                .orElse(WorldTypes.NORMAL);
        Object rawGen = map == null ? null : map.get("generator");
        String generator = rawGen == null ? null : rawGen.toString();
        if (generator != null && generator.isBlank()) {
            generator = null;
        }
        return new WorldMarker(type, generator);
    }

    // ------------------------------------------------------------------ file I/O

    /**
     * Read the marker from {@code worldFolder}, or {@code null} when the folder is {@code null}, the
     * marker file is absent, or it carries no usable {@code type}. Never throws — a malformed marker
     * must not break the reconnect scan; {@link YamlConfiguration#loadConfiguration(File)} already
     * swallows parse errors and yields an empty document.
     *
     * <p>A present-but-damaged marker (empty, truncated, or missing {@code type}) returns
     * {@code null} rather than a NORMAL default. That matters: {@code reconnect} compares a read
     * marker against the registry, and asserting NORMAL for a corrupt marker would let it
     * "correct" a real {@code SKYBLOCK_CLASSIC} world down to NORMAL and drop its generator. A
     * {@code null} instead falls through to the admin-supplied-type path, which is the safe default.
     */
    public static WorldMarker read(File worldFolder) {
        if (worldFolder == null) {
            return null;
        }
        File file = new File(worldFolder, FILE_NAME);
        if (!file.isFile()) {
            return null;
        }
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String rawType = yaml.getString("type");
            // No usable, recognised type -> treat as "no marker" (fall through to the admin arg),
            // never as a NORMAL default that could downgrade a real skyblock world.
            if (WorldTypes.parse(rawType).isEmpty()) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("type", rawType);
            map.put("generator", yaml.getString("generator"));
            return fromMap(map);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Write the marker into {@code worldFolder}. Returns {@code true} on success, {@code false}
     * (logged, never thrown) when the folder is missing or the write fails — a marker write must
     * never break world creation.
     */
    public boolean write(File worldFolder, Logger logger) {
        if (worldFolder == null || !worldFolder.isDirectory()) {
            if (logger != null) {
                logger.warning("Cannot write world marker: folder missing " + worldFolder);
            }
            return false;
        }
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            for (Map.Entry<String, Object> e : toMap().entrySet()) {
                yaml.set(e.getKey(), e.getValue());
            }
            yaml.save(new File(worldFolder, FILE_NAME));
            return true;
        } catch (Exception e) {
            if (logger != null) {
                logger.log(Level.WARNING, "Failed to write world marker in " + worldFolder, e);
            }
            return false;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorldMarker that)) return false;
        return type == that.type && Objects.equals(generator, that.generator);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, generator);
    }

    @Override
    public String toString() {
        return "WorldMarker{type=" + type + ", generator=" + generator + '}';
    }
}
