/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.generators;

import org.bukkit.WorldCreator;
import org.xpfarm.worldcrud.WorldTypes;
import org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGenerator;

/**
 * Single source of truth for the persisted generator ids and for reattaching the matching custom
 * {@link org.bukkit.generator.ChunkGenerator} to a {@link WorldCreator}.
 *
 * <p>The registry persists a world's generator as one of these ids ({@code null} for plain NORMAL
 * terrain); on auto-load, create, reload and reset the same id must reattach the same generator, or
 * a skyblock/flat world silently degrades to NORMAL after a restart. Before this class the skyblock
 * branch was copy-pasted into {@code WorldManager} and {@code WorldRegistry} independently; adding
 * FLAT as a second custom generator made a shared seam worth extracting so the two can never drift.
 */
public final class WorldGenerators {

    /** Generator id persisted for classic-skyblock worlds. */
    public static final String SKYBLOCK_CLASSIC = "SKYBLOCK_CLASSIC";

    /** Generator id persisted for superflat creative/flat worlds. */
    public static final String FLAT = "FLAT";

    /** Generator id persisted for aquatic-lagoon twin-islet skyblock worlds. */
    public static final String SKYBLOCK_ISLAND = "SKYBLOCK_ISLAND";

    /** Generator id persisted for Mandelbrot-fractal geode worlds (bare id = classic preset). */
    public static final String MANDELBROT = "MANDELBROT";

    private WorldGenerators() {
    }

    /**
     * The generator id to persist for {@code type}, or {@code null} when the type needs no custom
     * generator (plain NORMAL terrain). Pure and server-free.
     */
    public static String idFor(WorldTypes type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case SKYBLOCK_CLASSIC -> SKYBLOCK_CLASSIC;
            case FLAT -> FLAT;
            case SKYBLOCK_ISLAND -> SKYBLOCK_ISLAND;
            case MANDELBROT -> MANDELBROT;
            case NORMAL -> null;
        };
    }

    /**
     * Param-aware overload: for {@link WorldTypes#MANDELBROT} with a non-blank {@code param}, the
     * persisted id carries the preset/seed as {@code MANDELBROT:<param>} (trimmed); every other
     * case (blank/null param, or a non-MANDELBROT type) is identical to {@link #idFor(WorldTypes)}.
     * Pure and server-free.
     */
    public static String idFor(WorldTypes type, String param) {
        if (type == WorldTypes.MANDELBROT && param != null && !param.isBlank()) {
            return MANDELBROT + ":" + param.trim();
        }
        return idFor(type);
    }

    /**
     * A persisted generator id split on its first {@code :} into the registry head and the
     * (possibly empty) trailing param, e.g. {@code MANDELBROT:seahorse} -> {@code (MANDELBROT,
     * "seahorse")}. An id with no colon (every non-MANDELBROT id today) splits to itself and an
     * empty param. Pure and server-free — shared by {@link #attach} and its unit test so the two
     * can never drift.
     */
    public record SplitId(String head, String param) {
    }

    static SplitId splitId(String generatorId) {
        int i = generatorId.indexOf(':');
        String head = i < 0 ? generatorId : generatorId.substring(0, i);
        String param = i < 0 ? "" : generatorId.substring(i + 1);
        return new SplitId(head, param);
    }

    /**
     * Attach the custom generator identified by {@code generatorId} to {@code creator}, if any. A
     * {@code null}/unknown id is a no-op (plain vanilla terrain). Custom generators also disable
     * vanilla structure generation, matching how the worlds were originally created.
     *
     * <p>{@code generatorId} is split on its first {@code :} so a MANDELBROT id carries its
     * preset/seed (e.g. {@code MANDELBROT:seahorse}); the other ids contain no colon, so the split
     * is identity for them and this is behavior-neutral.
     */
    public static void attach(WorldCreator creator, String generatorId) {
        if (generatorId == null) {
            return;
        }
        SplitId split = splitId(generatorId);
        switch (split.head()) {
            case SKYBLOCK_CLASSIC -> {
                creator.generator(new ClassicSkyblockGenerator());
                creator.generateStructures(false);
            }
            case FLAT -> {
                creator.generator(new FlatChunkGenerator());
                creator.generateStructures(false);
            }
            case SKYBLOCK_ISLAND -> {
                creator.generator(new IslandSkyblockGenerator());
                creator.generateStructures(false);
            }
            case MANDELBROT -> {
                creator.generator(MandelbrotChunkGenerator.forParam(split.param()));
                creator.generateStructures(false);
            }
            default -> {
                // Unknown id: leave vanilla terrain. Logged by callers if they care.
            }
        }
    }
}
