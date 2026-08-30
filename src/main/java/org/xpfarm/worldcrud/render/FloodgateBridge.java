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

import java.util.Objects;
import java.util.UUID;
import org.geysermc.floodgate.api.FloodgateApi;

/**
 * The real {@link BedrockBridge}, backed by the Floodgate API.
 *
 * <p>One of exactly two files in the plugin permitted to import {@code org.geysermc.*} (the other is
 * {@link BedrockFormRenderer}). Only ever constructed from {@link BedrockBridge#create} after it has
 * confirmed the {@code floodgate} plugin is enabled — never unconditionally — so the JVM never
 * touches this class (or its Geyser import) on a server without Floodgate.
 *
 * <p>{@link #isBedrock} uses {@link FloodgateApi#isFloodgatePlayer(UUID)}, never the UUID-prefix
 * test, which misdetects a Bedrock player who has linked a Java account.
 */
final class FloodgateBridge implements BedrockBridge {

    private final FloodgateApi api;

    FloodgateBridge() {
        this(FloodgateApi.getInstance());
    }

    FloodgateBridge(FloodgateApi api) {
        this.api = Objects.requireNonNull(api, "api");
    }

    @Override
    public boolean isBedrock(UUID player) {
        return api.isFloodgatePlayer(player);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
