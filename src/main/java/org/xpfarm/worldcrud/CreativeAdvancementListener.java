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
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;

import java.util.ArrayList;

/**
 * Suppresses non-recipe advancements completed in the creative-managed world: the moment one is
 * granted, its awarded criteria are immediately revoked so it returns to incomplete and does not
 * stick. Recipe advancements are always kept so the recipe book keeps working in creative, and
 * survival/non-creative worlds are untouched. Prevent-new only — no retroactive cleanup.
 *
 * <p>The revoke/keep decision itself is the pure, server-free {@link CreativeAdvancementPolicy};
 * this listener only determines whether the player is in the creative-managed world (via
 * {@link CreativeWorldService#isCreativeWorld(String)}, so it also covers the future geobrot
 * creative world once that service manages it) and performs the actual revoke.
 */
public final class CreativeAdvancementListener implements Listener {

    private final CreativeWorldService creativeWorldService;

    public CreativeAdvancementListener(CreativeWorldService creativeWorldService) {
        this.creativeWorldService = creativeWorldService;
    }

    @EventHandler
    public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
        Player player = event.getPlayer();
        World world = player.getWorld();
        boolean inCreative = world != null && creativeWorldService.isCreativeWorld(world.getName());

        Advancement advancement = event.getAdvancement();
        String key = advancement.getKey().getKey();

        if (!CreativeAdvancementPolicy.shouldRevoke(inCreative, key)) {
            return;
        }

        AdvancementProgress progress = player.getAdvancementProgress(advancement);
        for (String criterion : new ArrayList<>(progress.getAwardedCriteria())) {
            progress.revokeCriteria(criterion);
        }
    }
}
