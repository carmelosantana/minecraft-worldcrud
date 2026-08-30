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

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Central translation of legacy {@code &} colour codes for rendered menu text — the equivalent of
 * pizza's {@code MenuText}, so a menu title or world label configured with {@code &b} renders
 * coloured on a Java chest and on a Bedrock form rather than leaking the raw code.
 *
 * <p>Both methods are pure and null/blank-safe and depend only on Adventure (already on the Paper
 * classpath, no server required), so they are unit-testable.
 */
public final class MenuText {

    private MenuText() {}

    /** Deserializes legacy {@code &} codes into a component; null/blank → {@link Component#empty()}. */
    public static Component java(String legacy) {
        if (legacy == null || legacy.isBlank()) {
            return Component.empty();
        }
        return LegacyComponentSerializer.legacyAmpersand().deserialize(legacy);
    }

    /**
     * Translates legacy {@code &} codes to {@code §} (section) codes, which Cumulus form fields
     * honour on Bedrock. Null/blank → {@code ""}.
     */
    public static String bedrock(String legacy) {
        if (legacy == null || legacy.isBlank()) {
            return "";
        }
        Component parsed = LegacyComponentSerializer.legacyAmpersand().deserialize(legacy);
        return LegacyComponentSerializer.legacySection().serialize(parsed);
    }
}
