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

import org.bukkit.Material;

/**
 * Pure decision logic for creative-world void protection: whether a player has fallen below the
 * world's safe floor and whether a block is a protected floor material. Holds no Bukkit runtime
 * state, so it is fully unit-testable without a server; a later Bukkit listener consumes these
 * decisions.
 */
public final class VoidProtection {

    private VoidProtection() {
    }

    /**
     * Whether a player at world-Y {@code y} has dropped below the world's lowest build layer and is
     * therefore falling into the void. {@code worldMinHeight} is {@code World#getMinHeight()}. Rescue
     * fires strictly below the floor so it never triggers during normal play (players stand above the
     * floor) yet catches the fall well before VOID damage (which starts at minHeight - 64).
     */
    public static boolean belowSafeThreshold(double y, int worldMinHeight) {
        return y < worldMinHeight;
    }

    /** Whether {@code material} is a protected floor block that must not be broken in a creative-managed world. */
    public static boolean isProtectedFloor(Material material) {
        return material == Material.BEDROCK;
    }
}
