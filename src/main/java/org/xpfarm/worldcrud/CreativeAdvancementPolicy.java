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

/**
 * Pure revoke/keep decision for a just-completed advancement: revoke it when the player is standing
 * in the creative-managed world (per {@link CreativeWorldService#isCreativeWorld(String)}), unless it
 * is a recipe advancement, which is always kept so the recipe book keeps working in creative.
 *
 * <p>Pulled out as a static, server-free predicate — like {@link CreativeWorldService}'s own
 * {@code isCreativeWorld} pure form — so the decision is unit-tested without a live server; the
 * actual grant-then-revoke wiring lives in {@link CreativeAdvancementListener}.
 */
public final class CreativeAdvancementPolicy {

    private static final String RECIPE_PREFIX = "recipes/";

    private CreativeAdvancementPolicy() {
    }

    /**
     * @param inCreativeManagedWorld whether the player is standing in the creative-managed world
     * @param advancementKey the key part of the advancement's namespaced key (namespace already
     *                        stripped), e.g. {@code story/mine_stone} or {@code recipes/misc/map}
     * @return {@code true} only when {@code inCreativeManagedWorld} is true and
     *         {@code advancementKey} does not start with {@code "recipes/"}; {@code false} for a
     *         null key, a non-creative world, or a recipe advancement
     */
    public static boolean shouldRevoke(boolean inCreativeManagedWorld, String advancementKey) {
        if (!inCreativeManagedWorld || advancementKey == null) {
            return false;
        }
        return !advancementKey.startsWith(RECIPE_PREFIX);
    }
}
