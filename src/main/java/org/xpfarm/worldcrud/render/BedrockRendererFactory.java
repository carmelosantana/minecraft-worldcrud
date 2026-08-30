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
import org.bukkit.plugin.Plugin;

/**
 * The single call site allowed to construct {@link BedrockFormRenderer}, gated on
 * {@link BedrockBridge#isAvailable()} so that class — and therefore Cumulus — is only ever linked
 * when Floodgate is present. JVM linking is lazy: the {@code new BedrockFormRenderer(...)} branch is
 * textually present but never executes when the bridge is unavailable, so Cumulus is never resolved
 * on a Floodgate-absent server. This mirrors pizza's {@code BedrockRendererFactory}.
 */
public final class BedrockRendererFactory {

    private BedrockRendererFactory() {}

    /**
     * @return a real {@link BedrockFormRenderer} when {@code bridge.isAvailable()}; {@code null}
     *     otherwise — a Bedrock player cannot exist on a Floodgate-absent server, so the Bedrock
     *     slot is provably unreachable, and the menu service falls back to the chest renderer.
     */
    public static MenuRenderer create(Plugin plugin, WorldSelectionSink sink, BedrockBridge bridge) {
        Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(bridge, "bridge");
        return bridge.isAvailable() ? new BedrockFormRenderer(plugin, sink, bridge) : null;
    }
}
