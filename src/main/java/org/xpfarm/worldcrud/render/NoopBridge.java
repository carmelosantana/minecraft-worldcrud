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

/**
 * The {@link BedrockBridge} used on a server without Floodgate: nobody is ever a Bedrock player and
 * Bedrock support is never available. Like {@link BedrockBridge}, it must never name a Geyser or
 * Cumulus type, so it can load on every server. One shared instance suffices (it holds no state).
 */
public final class NoopBridge implements BedrockBridge {

    public static final NoopBridge INSTANCE = new NoopBridge();

    private NoopBridge() {}

    @Override
    public boolean isBedrock(UUID player) {
        return false;
    }

    @Override
    public boolean isAvailable() {
        return false;
    }
}
