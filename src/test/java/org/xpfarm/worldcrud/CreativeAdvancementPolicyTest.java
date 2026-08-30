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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Table-driven, server-free tests for {@link CreativeAdvancementPolicy#shouldRevoke}: revoke only
 * in a creative-managed world, and never for recipe advancements (prefix match, not substring).
 */
class CreativeAdvancementPolicyTest {

    @ParameterizedTest(name = "inCreative={0}, key={1} -> shouldRevoke={2}")
    @CsvSource({
            "true,  story/mine_stone,                       true",
            "true,  adventure/kill_a_mob,                   true",
            "true,  end/root,                                true",
            "true,  recipes/misc/map,                        false",
            "true,  recipes/decorations/crafting_table,      false",
            "false, story/mine_stone,                        false",
            "false, recipes/misc/map,                        false",
            "false, adventure/kill_a_mob,                    false",
    })
    void shouldRevokeMatchesTable(boolean inCreative, String key, boolean expected) {
        assertEqualsDescriptive(expected, CreativeAdvancementPolicy.shouldRevoke(inCreative, key),
                "inCreativeManagedWorld=" + inCreative + ", advancementKey=" + key);
    }

    @Test
    void nullAdvancementKeyIsGuardedToFalse() {
        assertFalse(CreativeAdvancementPolicy.shouldRevoke(true, null),
                "a null advancement key must never be revoked (defensive guard, not thrown)");
    }

    @Test
    void prefixMatchRequiredNotSubstring() {
        assertTrue(CreativeAdvancementPolicy.shouldRevoke(true, "story/recipes_unlocked"),
                "a key that merely contains 'recipes/' but does not start with it must still revoke");
    }

    private static void assertEqualsDescriptive(boolean expected, boolean actual, String context) {
        if (expected) {
            assertTrue(actual, "expected revoke=true for " + context);
        } else {
            assertFalse(actual, "expected revoke=false (keep) for " + context);
        }
    }
}
