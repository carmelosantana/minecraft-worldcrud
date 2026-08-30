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

import org.bukkit.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-free tests for {@link WorldReconciler#discover}, the pure registry-vs-disk reconcile that
 * backs {@code /worldcrud reconnect}. Everything here is {@link File} I/O against a {@link TempDir}
 * plus plain maps — no Bukkit — mirroring {@link WorldFoldersTest}. The Bukkit wiring that feeds it
 * the container, primary-world name and loaded-world set is runtime-verified at gate 7a.
 */
class WorldReconcilerTest {

    private static final Logger LOG = Logger.getLogger("WorldReconcilerTest");

    private static File worldFolder(File parent, String name) throws IOException {
        File dir = new File(parent, name);
        assertTrue(dir.mkdirs() || dir.isDirectory());
        assertTrue(new File(dir, "level.dat").createNewFile());
        return dir;
    }

    private static File dimsDir(File container, String primary) {
        File dims = WorldFolders.dimensionsDir(container, primary);
        assertTrue(dims.mkdirs() || dims.isDirectory());
        return dims;
    }

    private static WorldEntry normalEntry(String name) {
        return new WorldEntry(name, WorldTypes.NORMAL, World.Environment.NORMAL, null, -1, null, null, true);
    }

    // ---------------------------------------------------------------- orphan detection

    @Test
    void detectsClassicOrphan(@TempDir File container) throws IOException {
        worldFolder(container, "arena");
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertEquals(1, report.orphaned().size());
        assertEquals("arena", report.orphaned().get(0).name());
    }

    @Test
    void detectsDimensionLayoutOrphan(@TempDir File container) throws IOException {
        File dims = dimsDir(container, "world");
        worldFolder(dims, "skyplot");
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertEquals(Set.of("skyplot"), report.orphanNames());
    }

    @Test
    void registeredWorldIsNotAnOrphan(@TempDir File container) throws IOException {
        worldFolder(container, "arena");
        Map<String, WorldEntry> registry = Map.of("arena", normalEntry("arena"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertTrue(report.orphaned().isEmpty());
    }

    @Test
    void netherAndEndFoldersAreGroupedNotAdopted(@TempDir File container) throws IOException {
        worldFolder(container, "custom");
        worldFolder(container, "custom_nether");
        worldFolder(container, "custom_the_end");
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertEquals(Set.of("custom"), report.orphanNames(),
                "only the base world is a managed orphan; its dimensions are grouped with it");
    }

    @Test
    void paperCoreDimensionFoldersAreSkipped(@TempDir File container) throws IOException {
        File dims = dimsDir(container, "world");
        worldFolder(dims, "overworld");
        worldFolder(dims, "the_nether");
        worldFolder(dims, "the_end");
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertTrue(report.orphaned().isEmpty(),
                "overworld/the_nether/the_end belong to the core worlds, never adopted as orphans");
    }

    @Test
    void emptyDirectoryIsNotAWorld(@TempDir File container) {
        assertTrue(new File(container, "not_a_world").mkdirs());
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertTrue(report.orphaned().isEmpty());
    }

    @Test
    void orphanTypeComesFromMarkerWhenPresent(@TempDir File container) throws IOException {
        File dir = worldFolder(container, "sky");
        new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC").write(dir, LOG);
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        ReconnectReport.Orphan orphan = report.orphaned().get(0);
        assertEquals(WorldTypes.SKYBLOCK_CLASSIC, orphan.detectedType());
        assertEquals("SKYBLOCK_CLASSIC", orphan.detectedGenerator());
        assertTrue(orphan.fromMarker());
    }

    @Test
    void orphanWithoutMarkerDefaultsToNormal(@TempDir File container) throws IOException {
        worldFolder(container, "plain");
        ReconnectReport.Orphan orphan =
                WorldReconciler.discover(container, "world", Map.of(), Set.of()).orphaned().get(0);
        assertEquals(WorldTypes.NORMAL, orphan.detectedType());
        assertNull(orphan.detectedGenerator());
        assertFalse(orphan.fromMarker());
    }

    // ---------------------------------------------------------------- missing detection

    @Test
    void registryWorldWithNoFolderIsMissing(@TempDir File container) {
        Map<String, WorldEntry> registry = Map.of("gone", normalEntry("gone"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertEquals(Set.of("gone"), Set.copyOf(report.missing()));
    }

    @Test
    void loadedWorldIsNeverMissing(@TempDir File container) {
        // No folder on disk, but the world is currently loaded -> present, not missing.
        Map<String, WorldEntry> registry = Map.of("live", normalEntry("live"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of("live"));
        assertTrue(report.missing().isEmpty());
    }

    @Test
    void presentRegistryWorldIsNotMissing(@TempDir File container) throws IOException {
        worldFolder(container, "here");
        Map<String, WorldEntry> registry = Map.of("here", normalEntry("here"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertTrue(report.missing().isEmpty());
    }

    // ---------------------------------------------------------------- type-mismatch detection

    @Test
    void markerDisagreeingWithRegistryTypeIsAMismatch(@TempDir File container) throws IOException {
        File dir = worldFolder(container, "sky");
        new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC").write(dir, LOG);
        // registry has it stuck as NORMAL (e.g. adopted before its type was known)
        Map<String, WorldEntry> registry = Map.of("sky", normalEntry("sky"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertEquals(1, report.mismatched().size());
        ReconnectReport.Mismatch m = report.mismatched().get(0);
        assertEquals("sky", m.name());
        assertEquals(WorldTypes.NORMAL, m.currentType());
        assertEquals(WorldTypes.SKYBLOCK_CLASSIC, m.detectedType());
        assertEquals("SKYBLOCK_CLASSIC", m.detectedGenerator());
    }

    @Test
    void markerMatchingRegistryTypeIsNotAMismatch(@TempDir File container) throws IOException {
        File dir = worldFolder(container, "sky");
        new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC").write(dir, LOG);
        Map<String, WorldEntry> registry = Map.of("sky",
                new WorldEntry("sky", WorldTypes.SKYBLOCK_CLASSIC, World.Environment.NORMAL,
                        "SKYBLOCK_CLASSIC", -1, null, null, true));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertTrue(report.mismatched().isEmpty());
    }

    @Test
    void registryWorldWithoutMarkerHasNoMismatch(@TempDir File container) throws IOException {
        worldFolder(container, "plain");
        Map<String, WorldEntry> registry = Map.of("plain", normalEntry("plain"));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertTrue(report.mismatched().isEmpty());
    }

    @Test
    void corruptMarkerDoesNotDowngradeSkyblockToNormal(@TempDir File container) throws IOException {
        // A real skyblock world whose marker got truncated must NOT be reported as a NORMAL
        // mismatch (which reconnect-all would "correct" by dropping its generator).
        File dir = worldFolder(container, "sky");
        Files.writeString(new File(dir, WorldMarker.FILE_NAME).toPath(), ""); // empty/corrupt marker
        Map<String, WorldEntry> registry = Map.of("sky",
                new WorldEntry("sky", WorldTypes.SKYBLOCK_CLASSIC, World.Environment.NORMAL,
                        "SKYBLOCK_CLASSIC", -1, null, null, true));
        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertTrue(report.mismatched().isEmpty(),
                "a corrupt marker reads as 'no marker', never as a NORMAL downgrade");
    }

    // ---------------------------------------------------------------- report helpers

    @Test
    void reportCombinesAllThreeCategories(@TempDir File container) throws IOException {
        File sky = worldFolder(container, "sky");                 // orphan w/ marker (skyblock)
        new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC").write(sky, LOG);
        worldFolder(container, "stuck");                          // registered NORMAL, marker skyblock
        new WorldMarker(WorldTypes.SKYBLOCK_CLASSIC, "SKYBLOCK_CLASSIC")
                .write(new File(container, "stuck"), LOG);
        Map<String, WorldEntry> registry = new LinkedHashMap<>();
        registry.put("stuck", normalEntry("stuck"));
        registry.put("gone", normalEntry("gone"));               // missing

        ReconnectReport report = WorldReconciler.discover(container, "world", registry, Set.of());
        assertFalse(report.isEmpty());
        assertEquals(Set.of("sky"), report.orphanNames());
        assertEquals(Set.of("gone"), Set.copyOf(report.missing()));
        assertEquals(Set.of("stuck"), Set.copyOf(report.mismatched().stream().map(ReconnectReport.Mismatch::name).toList()));
        // reconnectable = orphaned + missing names, for tab-completion
        assertEquals(Set.of("sky", "gone"), report.reconnectableNames());
    }

    @Test
    void emptyReportWhenNothingToDo(@TempDir File container) {
        ReconnectReport report = WorldReconciler.discover(container, "world", Map.of(), Set.of());
        assertTrue(report.isEmpty());
        assertTrue(report.orphaned().isEmpty());
        assertTrue(report.missing().isEmpty());
        assertTrue(report.mismatched().isEmpty());
    }
}
