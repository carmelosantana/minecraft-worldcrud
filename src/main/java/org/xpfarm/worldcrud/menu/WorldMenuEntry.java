/*
 * WorldCRUD - a world management utility plugin for Minecraft servers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.worldcrud.menu;

import java.util.Objects;

/**
 * One world button in the native world-jump menu.
 *
 * @param worldName the world to teleport to when this entry is selected (the registry/Bukkit name)
 * @param label     the display name shown to the player (world name unless overridden in config)
 * @param icon      a Bukkit {@code Material} name used as the chest icon / Bedrock button image
 * @param permission the per-world menu permission the player must hold, or {@code null} for none
 */
public record WorldMenuEntry(String worldName, String label, String icon, String permission) {

    public WorldMenuEntry {
        Objects.requireNonNull(worldName, "worldName");
        Objects.requireNonNull(label, "label");
    }
}
