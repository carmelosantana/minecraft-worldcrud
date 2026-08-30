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

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Immutable result of a registry-vs-disk reconcile (see {@link WorldReconciler#discover}). It holds
 * the three reconnect categories from the M2 spec:
 *
 * <ul>
 *   <li><b>orphaned</b> — a world folder on disk that is not in the registry, to be adopted;</li>
 *   <li><b>missing</b> — a registry entry whose folder is gone, surfaced but never auto-purged
 *       (a separate {@code /worldcrud forget} removes it);</li>
 *   <li><b>mismatched</b> — a registered world whose on-disk marker records a different
 *       type/generator than the registry, to be corrected (e.g. a skyblock world stuck as
 *       {@code NORMAL}).</li>
 * </ul>
 *
 * <p>Pure data holder — no Bukkit, no I/O.
 */
public final class ReconnectReport {

    /**
     * An on-disk world folder not present in the registry. {@code detectedType}/{@code
     * detectedGenerator} come from a {@link WorldMarker} if one is present (WorldCRUD-created
     * world), else default to {@link WorldTypes#NORMAL}/{@code null}; {@code fromMarker} records
     * which, so a caller can honour an explicit admin-supplied type over a default but under a
     * marker.
     */
    public record Orphan(String name, File folder, WorldTypes detectedType, String detectedGenerator,
                         boolean fromMarker) {
    }

    /**
     * A registered world whose on-disk marker disagrees with its registry type/generator. Applying
     * the correction rewrites the registry entry and reloads the world with the right generator.
     */
    public record Mismatch(String name, WorldTypes currentType, WorldTypes detectedType,
                           String detectedGenerator) {
    }

    private final List<Orphan> orphaned;
    private final List<String> missing;
    private final List<Mismatch> mismatched;

    public ReconnectReport(List<Orphan> orphaned, List<String> missing, List<Mismatch> mismatched) {
        this.orphaned = List.copyOf(orphaned);
        this.missing = List.copyOf(missing);
        this.mismatched = List.copyOf(mismatched);
    }

    public List<Orphan> orphaned() {
        return orphaned;
    }

    public List<String> missing() {
        return missing;
    }

    public List<Mismatch> mismatched() {
        return mismatched;
    }

    /** Whether the reconcile found nothing to report in any category. */
    public boolean isEmpty() {
        return orphaned.isEmpty() && missing.isEmpty() && mismatched.isEmpty();
    }

    /** Names of orphaned folders (ordered, de-duplicated). */
    public Set<String> orphanNames() {
        Set<String> names = new LinkedHashSet<>();
        for (Orphan o : orphaned) {
            names.add(o.name());
        }
        return Collections.unmodifiableSet(names);
    }

    /**
     * Names an admin can pass to {@code /worldcrud reconnect <name>} — the orphaned folders (adopt)
     * plus the missing entries (so the admin can see and, via {@code forget}, act on them). Used to
     * drive tab-completion.
     */
    public Set<String> reconnectableNames() {
        Set<String> names = new LinkedHashSet<>(orphanNames());
        names.addAll(missing);
        return Collections.unmodifiableSet(names);
    }
}
