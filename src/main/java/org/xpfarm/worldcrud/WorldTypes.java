package org.xpfarm.worldcrud;

import java.util.Optional;

public enum WorldTypes {
    NORMAL,
    SKYBLOCK_CLASSIC,
    FLAT,
    SKYBLOCK_ISLAND;

    /**
     * Parse a world-type string into a canonical {@link WorldTypes}.
     *
     * <p>Returns {@link Optional#empty()} for a {@code null}, blank, or unrecognized
     * string. Deciding what to do with an absent argument (e.g. defaulting to
     * {@link #NORMAL}) is the caller's concern — this method never silently coerces
     * an unknown type. Matching is case-insensitive.
     */
    public static Optional<WorldTypes> parse(String type) {
        if (type == null || type.trim().isEmpty()) {
            return Optional.empty();
        }

        try {
            return Optional.of(valueOf(type.toUpperCase().trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static String[] getValidTypes() {
        WorldTypes[] types = values();
        String[] typeNames = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            typeNames[i] = types[i].name();
        }
        return typeNames;
    }
}
