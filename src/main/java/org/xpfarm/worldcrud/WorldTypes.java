package org.xpfarm.worldcrud;

import java.util.Optional;

public enum WorldTypes {
    NORMAL,
    SKYBLOCK_CLASSIC,
    FLAT,
    SKYBLOCK_ISLAND,
    MANDELBROT;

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

    /**
     * A parsed {@code /worldcrud create} type argument: the recognized {@link WorldTypes} plus an
     * optional trailing parameter (e.g. a MANDELBROT preset/seed). {@code param} is never
     * {@code null} — a bare type argument yields {@code ""}.
     */
    public record CreateArg(WorldTypes type, String param) {
    }

    /**
     * Parse a {@code /worldcrud create} type argument of the form {@code <type>} or
     * {@code <type>:<param>} into a {@link CreateArg}. The {@code :} split lives here (and only
     * here) rather than in {@link #parse}, so every other type — none of which contains a colon —
     * is unaffected: the split is identity for them and {@code param} is simply {@code ""}.
     *
     * <p>Returns {@link Optional#empty()} when the type head is absent or unrecognized (see
     * {@link #parse}); the parameter tail is preserved verbatim (not trimmed/cased) since presets
     * and seeds are the generator's concern, not this parser's.
     */
    public static Optional<CreateArg> parseCreateArg(String arg) {
        if (arg == null || arg.trim().isEmpty()) {
            return Optional.empty();
        }

        String[] parts = arg.split(":", 2);
        Optional<WorldTypes> type = parse(parts[0]);
        if (type.isEmpty()) {
            return Optional.empty();
        }

        String param = parts.length > 1 ? parts[1] : "";
        return Optional.of(new CreateArg(type.get(), param));
    }
}
