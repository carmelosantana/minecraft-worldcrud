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

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Whether a player is joining through Bedrock (Floodgate), and the seam {@link BedrockFormRenderer}
 * uses to ask.
 *
 * <p>Expressed purely in {@link UUID} / Bukkit terms — this interface must never name a Geyser or
 * Cumulus type in any signature, field, or annotation. That is what lets WorldCRUD load and enable
 * on a server without Floodgate: {@link #create(Plugin)} is the only method permitted to reference
 * {@link FloodgateBridge} by name, and it does so only after confirming Floodgate is present, so the
 * JVM never resolves {@code FloodgateBridge}'s Geyser imports on a Floodgate-absent server. This
 * mirrors the proven split in the sibling {@code xpfarm-pizza} plugin.
 */
public interface BedrockBridge {

    /** Whether {@code player} is connected through Floodgate (a Bedrock client). */
    boolean isBedrock(UUID player);

    /** Whether Bedrock support is present on this server at all. */
    boolean isAvailable();

    /**
     * Guarded factory: a real bridge only when the {@code floodgate} plugin is enabled, otherwise
     * {@link NoopBridge#INSTANCE}. This check — and only this check — decides whether
     * {@link FloodgateBridge}'s Geyser/Cumulus imports are ever touched.
     */
    static BedrockBridge create(Plugin plugin) {
        if (!Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            return NoopBridge.INSTANCE;
        }
        return new FloodgateBridge();
    }
}
