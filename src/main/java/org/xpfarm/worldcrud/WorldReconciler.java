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

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure registry-vs-disk reconcile backing {@code /worldcrud reconnect}. Given the world container,
 * the primary world name, the current registry snapshot and the set of loaded world names, it
 * produces a {@link ReconnectReport} of orphaned / missing / type-mismatched worlds.
 *
 * <p>Server-free: it uses only {@link File} I/O, {@link WorldFolders} (M1's layout-aware resolver)
 * and {@link WorldMarker}, so it is fully unit-testable against a temp directory. It <b>reuses
 * M1's resolver</b> rather than scanning the container's top level directly — on Paper 26.1 worlds
 * live under {@code <container>/<primary>/dimensions/minecraft/<name>}, not {@code
 * <container>/<name>}, so a naive top-level scan would find nothing. The scan and existence checks
 * both go through {@link WorldFolders}, covering the classic layout too.
 *
 * <p>Detection rules (M2 spec):
 * <ul>
 *   <li>A directory is a world only if {@link WorldFolders#looksLikeWorldFolder} (a {@code
 *       level.dat} / {@code region} / {@code data} / {@code paper-world.yml} marker).</li>
 *   <li>{@code <name>_nether} / {@code <name>_the_end} folders are grouped with their base world and
 *       are never adopted as separate managed worlds.</li>
 *   <li>The Paper core dimension folder names ({@code overworld}/{@code the_nether}/{@code the_end})
 *       are skipped — they belong to the core worlds.</li>
 * </ul>
 */
public final class WorldReconciler {

    private static final String NETHER_SUFFIX = "_nether";
    private static final String END_SUFFIX = "_the_end";

    /** Paper dimension folder names for the core worlds; never adopted as standalone orphans. */
    private static final Set<String> CORE_DIMENSION_NAMES = Set.of("overworld", "the_nether", "the_end");

    private WorldReconciler() {
    }

    /**
     * Reconcile the {@code registry} against what is on disk under {@code container}.
     *
     * @param container       the world container ({@code Bukkit.getWorldContainer()} at runtime)
     * @param primaryWorld    the primary world name anchoring the Paper dimension layout (nullable)
     * @param registry        current registry snapshot (name -> entry)
     * @param loadedNames     names of currently-loaded worlds (never flagged missing)
     */
    public static ReconnectReport discover(File container, String primaryWorld,
                                           Map<String, WorldEntry> registry, Set<String> loadedNames) {
        Map<String, WorldEntry> reg = registry != null ? registry : Map.of();
        Set<String> loaded = loadedNames != null ? loadedNames : Set.of();

        List<ReconnectReport.Orphan> orphaned = findOrphans(container, primaryWorld, reg);
        List<String> missing = findMissing(container, primaryWorld, reg, loaded);
        List<ReconnectReport.Mismatch> mismatched = findMismatches(container, primaryWorld, reg);
        return new ReconnectReport(orphaned, missing, mismatched);
    }

    // ------------------------------------------------------------------ orphans

    private static List<ReconnectReport.Orphan> findOrphans(File container, String primaryWorld,
                                                            Map<String, WorldEntry> registry) {
        // name -> folder, de-duplicated across both layouts (classic wins, matching resolveExisting).
        Map<String, File> candidates = new LinkedHashMap<>();
        collectWorldDirs(container, candidates);                               // classic top-level
        collectWorldDirs(WorldFolders.dimensionsDir(container, primaryWorld), candidates); // dimensions

        List<ReconnectReport.Orphan> orphans = new ArrayList<>();
        for (Map.Entry<String, File> e : candidates.entrySet()) {
            String name = e.getKey();
            if (CORE_DIMENSION_NAMES.contains(name)) {
                continue; // core dimension folder, adopted with the core worlds, not standalone
            }
            if (isDimensionChild(name)) {
                continue; // <base>_nether / <base>_the_end -> grouped with its base world
            }
            if (registry.containsKey(name)) {
                continue; // already managed
            }
            File folder = e.getValue();
            WorldMarker marker = WorldMarker.read(folder);
            WorldTypes type = marker != null ? marker.getType() : WorldTypes.NORMAL;
            String generator = marker != null ? marker.getGenerator() : null;
            orphans.add(new ReconnectReport.Orphan(name, folder, type, generator, marker != null));
        }
        return orphans;
    }

    /** Add every {@link WorldFolders#looksLikeWorldFolder} child of {@code parent} keyed by name. */
    private static void collectWorldDirs(File parent, Map<String, File> into) {
        if (parent == null) {
            return;
        }
        File[] children = parent.listFiles(File::isDirectory);
        if (children == null) {
            return;
        }
        for (File dir : children) {
            if (!WorldFolders.looksLikeWorldFolder(dir)) {
                continue;
            }
            into.putIfAbsent(dir.getName(), dir); // first layout (classic) wins on a name clash
        }
    }

    private static boolean isDimensionChild(String name) {
        return name.endsWith(NETHER_SUFFIX) || name.endsWith(END_SUFFIX);
    }

    // ------------------------------------------------------------------ missing

    private static List<String> findMissing(File container, String primaryWorld,
                                            Map<String, WorldEntry> registry, Set<String> loaded) {
        List<String> missing = new ArrayList<>();
        for (String name : registry.keySet()) {
            if (loaded.contains(name)) {
                continue; // loaded worlds are present by definition
            }
            if (WorldFolders.resolveExisting(container, primaryWorld, name) == null) {
                missing.add(name);
            }
        }
        return missing;
    }

    // ------------------------------------------------------------------ type mismatch

    private static List<ReconnectReport.Mismatch> findMismatches(File container, String primaryWorld,
                                                                 Map<String, WorldEntry> registry) {
        List<ReconnectReport.Mismatch> mismatches = new ArrayList<>();
        for (Map.Entry<String, WorldEntry> e : registry.entrySet()) {
            String name = e.getKey();
            File folder = WorldFolders.resolveExisting(container, primaryWorld, name);
            if (folder == null) {
                continue; // gone -> that's a "missing", not a mismatch
            }
            WorldMarker marker = WorldMarker.read(folder);
            if (marker == null) {
                continue; // no marker to compare against; admin arg is the correction path
            }
            WorldEntry entry = e.getValue();
            boolean typeDiffers = marker.getType() != entry.getType();
            boolean generatorDiffers = !Objects.equals(marker.getGenerator(), entry.getGenerator());
            if (typeDiffers || generatorDiffers) {
                mismatches.add(new ReconnectReport.Mismatch(
                        name, entry.getType(), marker.getType(), marker.getGenerator()));
            }
        }
        return mismatches;
    }
}
