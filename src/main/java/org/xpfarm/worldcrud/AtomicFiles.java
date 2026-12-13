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
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Durable file writes and quarantine for plugin data files. Pure and server-free.
 */
public final class AtomicFiles {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    private AtomicFiles() {
    }

    /**
     * Replace {@code target} with {@code content} so a reader sees either the old file or the
     * complete new one, never a torn write: write a sibling temp file, fsync it, then atomically
     * move it over the target (falling back to a plain replace where the filesystem cannot move
     * atomically). The temp file is removed on failure. Throws on any I/O error; the original
     * target is then untouched.
     */
    public static void write(Path target, String content) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        if (dir != null) {
            Files.createDirectories(dir);
        }
        Path tmp = Files.createTempFile(dir, target.getFileName().toString() + ".", ".tmp");
        try {
            try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buf = ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
                while (buf.hasRemaining()) {
                    ch.write(buf);
                }
                ch.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** The quarantine path for {@code file} at {@code now}: {@code <name>.corrupt-<UTC stamp>}. */
    public static Path quarantinePath(Path file, Instant now) {
        return file.resolveSibling(file.getFileName() + ".corrupt-" + STAMP.format(now));
    }

    /**
     * Move {@code file} aside to {@link #quarantinePath} so it is preserved for manual recovery
     * and never overwritten. Returns the quarantine path.
     */
    public static Path quarantine(Path file, Instant now) throws IOException {
        Path dest = quarantinePath(file, now);
        return Files.move(file, dest);
    }

    /** Copy {@code file} to {@link #quarantinePath}, leaving the original in place. */
    public static Path quarantineCopy(Path file, Instant now) throws IOException {
        Path dest = quarantinePath(file, now);
        return Files.copy(file, dest);
    }
}
