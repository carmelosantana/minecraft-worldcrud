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
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

/**
 * Enforces the calm-builder rule that fire spread and explosions never happen in the creative world.
 *
 * <p>Fire spread and burn are already off via the {@code doFireTick} gamerule
 * {@link CreativeWorldService} sets; explosions have no gamerule, so TNT, beds, respawn anchors, and
 * end crystals are cancelled here whenever they detonate inside the creative world. Peaceful
 * difficulty already removes hostile mobs, so creeper explosions never arise in the first place.
 */
public final class CreativeWorldListener implements Listener {

    private final CreativeWorldService creativeWorldService;

    public CreativeWorldListener(CreativeWorldService creativeWorldService) {
        this.creativeWorldService = creativeWorldService;
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (isCreative(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (isCreative(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }

    private boolean isCreative(World world) {
        return world != null && creativeWorldService.isCreativeWorld(world.getName());
    }
}
