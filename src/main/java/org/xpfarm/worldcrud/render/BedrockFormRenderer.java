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

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.response.SimpleFormResponse;
import org.geysermc.floodgate.api.FloodgateApi;
import org.xpfarm.worldcrud.menu.WorldMenu;
import org.xpfarm.worldcrud.menu.WorldMenuEntry;

/**
 * Renders a {@link WorldMenu} as a Cumulus {@code SimpleForm} for a Bedrock (Floodgate) player.
 *
 * <p>One of exactly two files permitted to import {@code org.geysermc.*} (the other is
 * {@link FloodgateBridge}). Never constructed except via {@link BedrockRendererFactory}, which is
 * gated on Floodgate being present, and {@link MenuRenderer}/{@link WorldSelectionSink} are
 * deliberately Geyser-free so a caller can hold a {@code MenuRenderer} without forcing this class to
 * load.
 *
 * <p>Buttons are text (world name + online count): a Cumulus {@code SimpleForm} button image needs a
 * texture path or URL, which the Java-chest {@code Material} icons are not, so no image is attached
 * rather than sending an invalid one. Selection is resolved by the response index into the exact
 * entry list submitted, captured in the handler closure so it can never resolve against a different
 * list. {@link BedrockBridge#isBedrock} is re-checked immediately before {@code sendForm} because
 * {@code FloodgateApi.sendForm} silently returns true for a Java UUID.
 */
public final class BedrockFormRenderer implements MenuRenderer {

    private final Plugin plugin;
    private final WorldSelectionSink sink;
    private final BedrockBridge bridge;

    public BedrockFormRenderer(Plugin plugin, WorldSelectionSink sink, BedrockBridge bridge) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.bridge = Objects.requireNonNull(bridge, "bridge");
    }

    @Override
    public void open(Player player, WorldMenu menu) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menu, "menu");

        UUID id = player.getUniqueId();
        List<WorldMenuEntry> entries = menu.entries();

        SimpleForm.Builder builder = SimpleForm.builder().title(MenuText.bedrock(menu.title()));
        for (WorldMenuEntry entry : entries) {
            builder.button(buttonLabel(entry));
        }
        builder.validResultHandler(response -> onValid(id, entries, response));

        SimpleForm form = builder.build();

        if (!bridge.isBedrock(id)) {
            return;
        }
        FloodgateApi.getInstance().sendForm(id, form);
    }

    private static String buttonLabel(WorldMenuEntry entry) {
        World world = Bukkit.getWorld(entry.worldName());
        int online = world != null ? world.getPlayers().size() : 0;
        return MenuText.bedrock(entry.label()) + "\n§7" + online + " online";
    }

    private void onValid(UUID id, List<WorldMenuEntry> entries, SimpleFormResponse response) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) {
            return; // Floodgate can invoke this after the player disconnected
        }
        int clicked = response.clickedButtonId();
        if (clicked < 0 || clicked >= entries.size()) {
            plugin.getLogger().warning("world menu got an out-of-range form response ("
                    + clicked + " of " + entries.size() + " buttons); ignoring");
            return;
        }
        sink.select(player, entries.get(clicked));
    }
}
