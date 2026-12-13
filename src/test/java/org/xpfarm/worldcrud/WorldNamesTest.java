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
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Server-free tests for {@link WorldNames} and the containment guard in {@link WorldFolders}. */
class WorldNamesTest {

    @Test
    void strictNewNamesAcceptPlainNames() {
        assertTrue(WorldNames.isValidNewName("world"));
        assertTrue(WorldNames.isValidNewName("Sky_Block-2"));
        assertTrue(WorldNames.isValidNewName("a".repeat(64)));
    }

    @Test
    void strictNewNamesRejectPathsReservedAndOddCharacters() {
        for (String bad : new String[] {
                null, "", "..", ".", "../evil", "a/b", "a\\b", "/etc", "with space", "dot.name",
                "a".repeat(65), "nul\0", "CON", "nul", "plugins", "Logs", "dimensions", "wörld"}) {
            assertFalse(WorldNames.isValidNewName(bad), "should reject: " + bad);
        }
    }

    @Test
    void existingNamesAreLenientButRefuseTraversal() {
        assertTrue(WorldNames.isSafeExistingName("Old World 1.12"));
        assertTrue(WorldNames.isSafeExistingName("wörld"));
        for (String bad : new String[] {null, "", "  ", ".", "..", "../x", "x/..", "a/b", "a\\b", "a\0b"}) {
            assertFalse(WorldNames.isSafeExistingName(bad), "should reject: " + bad);
        }
    }

    @Test
    void containmentIsStrictlyInsideTheRoot(@TempDir Path tmp) throws IOException {
        Path root = Files.createDirectories(tmp.resolve("server"));
        Path world = Files.createDirectories(root.resolve("world"));
        assertTrue(WorldNames.isContained(root, world));
        assertTrue(WorldNames.isContained(root, root.resolve("not-yet-created")));
        assertFalse(WorldNames.isContained(root, root));
        assertFalse(WorldNames.isContained(root, root.resolve("..")));
        assertFalse(WorldNames.isContained(root, root.resolve("../outside")));
        assertFalse(WorldNames.isContained(root, tmp));
    }

    @Test
    void containmentFollowsSymlinksOutOfTheRoot(@TempDir Path tmp) throws IOException {
        Path root = Files.createDirectories(tmp.resolve("server"));
        Path outside = Files.createDirectories(tmp.resolve("precious"));
        Path link = root.resolve("linked");
        try {
            Files.createSymbolicLink(link, outside);
        } catch (UnsupportedOperationException | IOException e) {
            return; // filesystem without symlinks: nothing to check
        }
        assertFalse(WorldNames.isContained(root, link));
    }

    @Test
    void resolveExistingRefusesTraversalOutOfTheContainer(@TempDir File tmp) throws IOException {
        File container = new File(tmp, "server");
        assertTrue(container.mkdirs());
        // A real world folder that sits OUTSIDE the container, reachable as "../outside".
        File outside = new File(tmp, "outside");
        assertTrue(new File(outside, "region").mkdirs());
        assertNull(WorldFolders.resolveExisting(container, "world", "../outside"));
        assertNull(WorldFolders.resolveExisting(container, "..", "outside"));
    }
}
