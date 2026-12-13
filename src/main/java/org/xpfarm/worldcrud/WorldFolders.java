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

/**
 * Layout-aware resolver for on-disk world folders. Pure and server-free (no Bukkit calls) so it is
 * unit-testable — callers pass in the world container and the primary world's name.
 *
 * <p>Two on-disk layouts are recognised:
 * <ul>
 *   <li><b>Classic:</b> {@code <container>/<name>} — the historical Bukkit layout, still used by
 *       many Paper builds.</li>
 *   <li><b>Dimension:</b> {@code <container>/<primary>/dimensions/minecraft/<name>} — the layout
 *       observed on the Paper 26.1 gate-7a build, where every world (core and plugin-created) is
 *       stored as a dimension nested under the primary world folder and has no per-world
 *       {@code level.dat}.</li>
 * </ul>
 *
 * <p>Constructing {@code new File(container, name)} alone (the classic assumption) makes every
 * runtime-created world look "missing" after a restart on the dimension-layout build, which is the
 * defect this class exists to fix. Prefer {@code world.getWorldFolder()} when a live {@link
 * org.bukkit.World} is in hand (it already returns the correct path); this resolver is for the
 * checks that must CONSTRUCT a path from a world name (existence/adoption/auto-load).
 */
public final class WorldFolders {

    private WorldFolders() {
    }

    /**
     * Whether {@code dir} is an existing directory that carries at least one world marker: a
     * {@code level.dat} file, a {@code region} directory, a {@code data} directory, or a
     * {@code paper-world.yml} file. Lenient enough to recognise both the classic and the dimension
     * layouts, strict enough to reject a random empty directory.
     */
    public static boolean looksLikeWorldFolder(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        return new File(dir, "level.dat").isFile()
                || new File(dir, "region").isDirectory()
                || new File(dir, "data").isDirectory()
                || new File(dir, "paper-world.yml").isFile();
    }

    /**
     * The dimension root {@code <container>/<primaryWorldName>/dimensions/minecraft} under which the
     * dimension layout nests every world folder. Returns {@code null} when {@code primaryWorldName}
     * is {@code null} or blank (no primary world to anchor the path).
     */
    public static File dimensionsDir(File container, String primaryWorldName) {
        if (container == null || primaryWorldName == null || primaryWorldName.isBlank()) {
            return null;
        }
        return new File(new File(new File(container, primaryWorldName), "dimensions"), "minecraft");
    }

    /**
     * Resolve the on-disk folder for a world named {@code name}, checking both layouts in order:
     * <ol>
     *   <li>classic: {@code new File(container, name)}</li>
     *   <li>dimension: {@code new File(dimensionsDir(container, primaryWorldName), name)}</li>
     * </ol>
     * Returns the first candidate that {@link #looksLikeWorldFolder}, or {@code null} if neither
     * exists. Classic is checked first to stay forward-compatible with Paper builds that still use it.
     *
     * <p>Safety: a name that could address another directory (path separators, {@code ..}; see
     * {@link WorldNames#isSafeExistingName}) resolves to {@code null}, and so does any candidate
     * whose real path is not strictly inside {@code container} (e.g. a symlink pointing elsewhere).
     */
    public static File resolveExisting(File container, String primaryWorldName, String name) {
        if (container == null || !WorldNames.isSafeExistingName(name)) {
            return null;
        }
        File classic = new File(container, name);
        if (looksLikeWorldFolder(classic) && WorldNames.isContained(container.toPath(), classic.toPath())) {
            return classic;
        }
        File dims = WorldNames.isSafeExistingName(primaryWorldName)
                ? dimensionsDir(container, primaryWorldName) : null;
        if (dims != null) {
            File dimension = new File(dims, name);
            if (looksLikeWorldFolder(dimension)
                    && WorldNames.isContained(container.toPath(), dimension.toPath())) {
                return dimension;
            }
        }
        return null;
    }
}
