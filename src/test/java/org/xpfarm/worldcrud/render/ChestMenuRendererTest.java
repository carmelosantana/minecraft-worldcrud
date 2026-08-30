/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.render;

import org.junit.jupiter.api.Test;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure slot-arithmetic coverage for the paged chest renderer (no server needed). */
class ChestMenuRendererTest {

    private static List<WorldMenuEntry> entries(int count) {
        List<WorldMenuEntry> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new WorldMenuEntry("w" + i, "w" + i, "GRASS_BLOCK", null));
        }
        return list;
    }

    @Test
    void pageCountIsAtLeastOneAndRoundsUp() {
        assertEquals(1, ChestMenuRenderer.pageCount(0));
        assertEquals(1, ChestMenuRenderer.pageCount(1));
        assertEquals(1, ChestMenuRenderer.pageCount(45));
        assertEquals(2, ChestMenuRenderer.pageCount(46));
        assertEquals(2, ChestMenuRenderer.pageCount(90));
        assertEquals(3, ChestMenuRenderer.pageCount(91));
    }

    @Test
    void pageSliceReturnsTheRightWindow() {
        List<WorldMenuEntry> all = entries(50);
        assertEquals(45, ChestMenuRenderer.pageSlice(all, 0).size());
        assertEquals("w0", ChestMenuRenderer.pageSlice(all, 0).get(0).worldName());
        List<WorldMenuEntry> second = ChestMenuRenderer.pageSlice(all, 1);
        assertEquals(5, second.size());
        assertEquals("w45", second.get(0).worldName());
        // A page past the end is empty, not an exception.
        assertEquals(0, ChestMenuRenderer.pageSlice(all, 5).size());
    }
}
