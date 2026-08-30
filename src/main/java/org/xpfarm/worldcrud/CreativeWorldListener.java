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

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/**
 * Enforces creative-world safety and calm-builder rules: fire spread and explosions never happen in
 * the creative world, players who fall into the void are rescued back to spawn, and the bedrock
 * floor cannot be broken.
 *
 * <p>Fire spread and burn are already off via the {@code doFireTick} gamerule
 * {@link CreativeWorldService} sets; explosions have no gamerule, so TNT, beds, respawn anchors, and
 * end crystals are cancelled here whenever they detonate inside the creative world. Peaceful
 * difficulty already removes hostile mobs, so creeper explosions never arise in the first place.
 *
 * <p>Void rescue is two-layered: {@link #onPlayerMove} proactively teleports a player back to spawn
 * the moment they drop below the world's floor, and {@link #onEntityDamage} is a backstop that
 * cancels actual VOID damage and rescues on any arrival path the move check might miss. Both defer
 * their y/material decisions to the pure {@link VoidProtection} logic and read
 * {@link CreativeWorldService#settings()} live so {@code /worldcrud reload} takes effect
 * immediately.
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

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        World world = to.getWorld();
        if (world == null || !VoidProtection.belowSafeThreshold(to.getY(), world.getMinHeight())) {
            return; // common case: above the floor — no config parse at all
        }
        CreativeWorldService.CreativeSettings settings = creativeWorldService.settings();
        if (!CreativeWorldService.isCreativeWorld(world.getName(), settings) || !settings.voidProtection()) {
            return;
        }
        Player player = event.getPlayer();
        player.teleport(safeSpawn(world));
        player.setFallDistance(0f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID) {
            return;
        }
        World world = player.getWorld();
        CreativeWorldService.CreativeSettings settings = creativeWorldService.settings();
        if (world == null || !CreativeWorldService.isCreativeWorld(world.getName(), settings) || !settings.voidProtection()) {
            return;
        }
        event.setCancelled(true);
        player.teleport(safeSpawn(world));
        player.setFallDistance(0f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        World world = event.getBlock().getWorld();
        CreativeWorldService.CreativeSettings settings = creativeWorldService.settings();
        if (world == null || !CreativeWorldService.isCreativeWorld(world.getName(), settings) || !settings.protectFloor()) {
            return;
        }
        if (VoidProtection.isProtectedFloor(event.getBlock().getType())) {
            event.setCancelled(true);
        }
    }

    private boolean isCreative(World world) {
        return world != null && creativeWorldService.isCreativeWorld(world.getName());
    }

    private static Location safeSpawn(World world) {
        return world.getSpawnLocation();
    }
}
