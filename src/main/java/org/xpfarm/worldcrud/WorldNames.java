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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Central world-name and world-path safety rules. Pure and server-free so it is unit-testable.
 *
 * <ul>
 *   <li>{@link #isValidNewName} is the strict rule for names WorldCRUD is about to CREATE on disk
 *       (create, rename target): {@code [A-Za-z0-9_-]{1,64}} and not a reserved name.</li>
 *   <li>{@link #isSafeExistingName} is the lenient rule for worlds that may already exist under a
 *       name the strict rule would reject (spaces, dots, unicode): it only refuses names that could
 *       address a different directory (path separators, {@code .}/{@code ..}, NUL).</li>
 *   <li>{@link #isContained} is the last line of defence before any move, load or recursive delete:
 *       the real (symlink-resolved) path must sit strictly inside the server world container.</li>
 * </ul>
 */
public final class WorldNames {

    /** Maximum length of a newly created world name. */
    public static final int MAX_LENGTH = 64;

    private static final Pattern NEW_NAME = Pattern.compile("^[A-Za-z0-9_\\-]{1," + MAX_LENGTH + "}$");

    /**
     * Names that are refused for new worlds (case-insensitive): Windows device names, which cannot
     * be folder names there, and server directories that a classic-layout world folder would
     * collide with.
     */
    private static final Set<String> RESERVED = Set.of(
            "con", "prn", "aux", "nul",
            "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
            "plugins", "logs", "cache", "config", "libraries", "versions", "crash-reports",
            "debug", "dimensions");

    private WorldNames() {
    }

    /** Whether {@code name} is acceptable for a world WorldCRUD is about to create on disk. */
    public static boolean isValidNewName(String name) {
        return name != null
                && NEW_NAME.matcher(name).matches()
                && !RESERVED.contains(name.toLowerCase(Locale.ROOT));
    }

    /**
     * Whether {@code name} is safe to resolve as a single folder name under the world container:
     * not blank, not {@code .} or {@code ..}, and free of path separators and NUL. Existing worlds
     * with otherwise unusual names still pass.
     */
    public static boolean isSafeExistingName(String name) {
        if (name == null || name.isBlank() || name.length() > 255) {
            return false;
        }
        if (name.equals(".") || name.equals("..")) {
            return false;
        }
        return name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }

    /** One-line explanation of {@link #isValidNewName} for player-facing error messages. */
    public static String newNameRule() {
        return "World names must be 1-" + MAX_LENGTH
                + " characters of letters, digits, '_' or '-', and not a reserved name.";
    }

    /**
     * Whether {@code candidate} resolves (following symlinks) to a path strictly inside
     * {@code root}. A candidate that does not exist yet is resolved through its nearest existing
     * ancestor. The root itself is not "contained". Any I/O error answers {@code false}.
     */
    public static boolean isContained(Path root, Path candidate) {
        if (root == null || candidate == null) {
            return false;
        }
        try {
            Path realRoot = root.toAbsolutePath().normalize().toRealPath();
            Path realCandidate = realish(candidate.toAbsolutePath().normalize());
            return realCandidate.startsWith(realRoot) && !realCandidate.equals(realRoot);
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    /** Real path of {@code p}, or of its nearest existing ancestor with the remainder appended. */
    private static Path realish(Path p) throws IOException {
        if (Files.exists(p)) {
            return p.toRealPath();
        }
        Path parent = p.getParent();
        if (parent == null) {
            return p;
        }
        return realish(parent).resolve(p.getFileName().toString()).normalize();
    }
}
