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

import org.bukkit.entity.Player;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;

/**
 * Receives a resolved world selection from any {@link MenuRenderer}, regardless of which platform
 * rendered it. A renderer's only job is turning a click/response back into a {@code (player, entry)}
 * pair and calling {@link #select}; the teleport (and any re-check) lives on the implementation.
 * Like {@link MenuRenderer}, this interface must never name a Geyser or Cumulus type.
 */
public interface WorldSelectionSink {

    void select(Player player, WorldMenuEntry entry);
}
