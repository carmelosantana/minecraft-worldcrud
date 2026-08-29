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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure, server-free tests for {@link WorldFolders}, the layout-aware world-folder resolver.
 *
 * <p>These cover both the classic layout ({@code container/<name>}) and the Paper 26.1 dimension
 * layout ({@code container/<primary>/dimensions/minecraft/<name>}) observed at gate 7a. The Bukkit
 * wiring that feeds these methods the container and primary world name (via
 * {@code Bukkit.getWorldContainer()} / {@code Bukkit.getWorlds()}) is runtime-only and verified at
 * gate 7a; only the pure path logic is exercised here.
 */
class WorldFoldersTest {

    private static File mkdir(File parent, String name) throws IOException {
        File dir = new File(parent, name);
        assertTrue(dir.mkdirs() || dir.isDirectory(), "failed to create " + dir);
        return dir;
    }

    private static void touch(File dir, String name) throws IOException {
        assertTrue(new File(dir, name).createNewFile(), "failed to create file " + name);
    }

    // ---------------------------------------------------------------- looksLikeWorldFolder

    @Test
    void looksLikeWorldFolder_trueForLevelDat(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "w");
        touch(dir, "level.dat");
        assertTrue(WorldFolders.looksLikeWorldFolder(dir));
    }

    @Test
    void looksLikeWorldFolder_trueForRegionDir(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "w");
        mkdir(dir, "region");
        assertTrue(WorldFolders.looksLikeWorldFolder(dir));
    }

    @Test
    void looksLikeWorldFolder_trueForDataDir(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "w");
        mkdir(dir, "data");
        assertTrue(WorldFolders.looksLikeWorldFolder(dir));
    }

    @Test
    void looksLikeWorldFolder_trueForPaperWorldYml(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "w");
        touch(dir, "paper-world.yml");
        assertTrue(WorldFolders.looksLikeWorldFolder(dir));
    }

    @Test
    void looksLikeWorldFolder_falseForEmptyDir(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "empty");
        assertFalse(WorldFolders.looksLikeWorldFolder(dir));
    }

    @Test
    void looksLikeWorldFolder_falseForNonExistentPath(@TempDir File tmp) {
        assertFalse(WorldFolders.looksLikeWorldFolder(new File(tmp, "ghost")));
    }

    @Test
    void looksLikeWorldFolder_falseForNull() {
        assertFalse(WorldFolders.looksLikeWorldFolder(null));
    }

    @Test
    void looksLikeWorldFolder_falseForPlainFile(@TempDir File tmp) throws IOException {
        File dir = mkdir(tmp, "w");
        touch(dir, "level.dat");
        assertFalse(WorldFolders.looksLikeWorldFolder(new File(dir, "level.dat")));
    }

    // ---------------------------------------------------------------- dimensionsDir

    @Test
    void dimensionsDir_buildsNestedPath(@TempDir File tmp) {
        File expected = new File(new File(new File(tmp, "world"), "dimensions"), "minecraft");
        assertEquals(expected, WorldFolders.dimensionsDir(tmp, "world"));
    }

    @Test
    void dimensionsDir_nullPrimaryName() {
        assertNull(WorldFolders.dimensionsDir(new File("/minecraft"), null));
    }

    @Test
    void dimensionsDir_blankPrimaryName() {
        assertNull(WorldFolders.dimensionsDir(new File("/minecraft"), "   "));
    }

    // ---------------------------------------------------------------- resolveExisting

    @Test
    void resolveExisting_findsClassicTopLevel(@TempDir File container) throws IOException {
        File classic = mkdir(container, "classicworld");
        mkdir(classic, "region");
        assertEquals(classic, WorldFolders.resolveExisting(container, "world", "classicworld"));
    }

    @Test
    void resolveExisting_findsDimensionLayout(@TempDir File container) throws IOException {
        // container/world/dimensions/minecraft/dimworld/region
        File dimsRoot = mkdir(container, "world");
        File dims = mkdir(mkdir(dimsRoot, "dimensions"), "minecraft");
        File dimworld = mkdir(dims, "dimworld");
        mkdir(dimworld, "region");
        assertEquals(dimworld, WorldFolders.resolveExisting(container, "world", "dimworld"));
    }

    @Test
    void resolveExisting_nullWhenNeitherExists(@TempDir File container) throws IOException {
        // Build the dimension tree but WITHOUT a "ghost" folder.
        mkdir(mkdir(mkdir(container, "world"), "dimensions"), "minecraft");
        assertNull(WorldFolders.resolveExisting(container, "world", "ghost"));
    }

    @Test
    void resolveExisting_prefersClassicWhenBothPresent(@TempDir File container) throws IOException {
        File classic = mkdir(container, "shared");
        mkdir(classic, "region");
        File dims = mkdir(mkdir(mkdir(container, "world"), "dimensions"), "minecraft");
        File dimShared = mkdir(dims, "shared");
        mkdir(dimShared, "region");
        assertEquals(classic, WorldFolders.resolveExisting(container, "world", "shared"));
    }

    @Test
    void resolveExisting_nullForNullOrBlankName(@TempDir File container) {
        assertNull(WorldFolders.resolveExisting(container, "world", null));
        assertNull(WorldFolders.resolveExisting(container, "world", "   "));
    }

    @Test
    void resolveExisting_nullForNullContainer() {
        assertNull(WorldFolders.resolveExisting(null, "world", "anyworld"));
    }

    @Test
    void resolveExisting_blankPrimaryFallsBackToClassicOnly(@TempDir File container) throws IOException {
        // With no primary world to anchor the dimension root, only the classic candidate is checked.
        File classic = mkdir(container, "classiconly");
        mkdir(classic, "region");
        assertEquals(classic, WorldFolders.resolveExisting(container, null, "classiconly"));
        assertNull(WorldFolders.resolveExisting(container, "  ", "missingdim"));
    }

    @Test
    void dimensionsDir_nullContainer() {
        assertNull(WorldFolders.dimensionsDir(null, "world"));
    }
}
