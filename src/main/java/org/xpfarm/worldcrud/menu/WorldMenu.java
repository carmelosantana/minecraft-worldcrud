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

import java.util.List;
import java.util.Objects;

/**
 * A rendered world-jump menu: a title and the permission-filtered, ordered list of world entries a
 * particular player may see. Immutable, so a renderer can safely capture it for the life of an open
 * screen even if the config is reloaded underneath.
 */
public record WorldMenu(String title, List<WorldMenuEntry> entries) {

    public WorldMenu {
        Objects.requireNonNull(title, "title");
        entries = entries == null ? List.of() : List.copyOf(entries);
    }
}
