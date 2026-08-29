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

import org.bukkit.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pure unit tests for {@link WorldCRUDCommand#parseDifficulty(String)}. The helper maps the
 * four difficulty names and the numeric 0..3 aliases to {@link Difficulty}; everything else is
 * {@link Optional#empty()}. No server is required — {@code Difficulty} is a plain enum.
 */
class ParseDifficultyTest {

    @Test
    void testParseNamedDifficulties() {
        assertEquals(Optional.of(Difficulty.PEACEFUL), WorldCRUDCommand.parseDifficulty("peaceful"));
        assertEquals(Optional.of(Difficulty.EASY), WorldCRUDCommand.parseDifficulty("easy"));
        assertEquals(Optional.of(Difficulty.NORMAL), WorldCRUDCommand.parseDifficulty("normal"));
        assertEquals(Optional.of(Difficulty.HARD), WorldCRUDCommand.parseDifficulty("hard"));
    }

    @Test
    void testParseIsCaseInsensitive() {
        assertEquals(Optional.of(Difficulty.PEACEFUL), WorldCRUDCommand.parseDifficulty("PEACEFUL"));
        assertEquals(Optional.of(Difficulty.EASY), WorldCRUDCommand.parseDifficulty("Easy"));
        assertEquals(Optional.of(Difficulty.HARD), WorldCRUDCommand.parseDifficulty("HaRd"));
    }

    @Test
    void testParseNumericAliases() {
        assertEquals(Optional.of(Difficulty.PEACEFUL), WorldCRUDCommand.parseDifficulty("0"));
        assertEquals(Optional.of(Difficulty.EASY), WorldCRUDCommand.parseDifficulty("1"));
        assertEquals(Optional.of(Difficulty.NORMAL), WorldCRUDCommand.parseDifficulty("2"));
        assertEquals(Optional.of(Difficulty.HARD), WorldCRUDCommand.parseDifficulty("3"));
    }

    @Test
    void testParseUnrecognizedReturnsEmpty() {
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty("nightmare"));
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty("5"));
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty("-1"));
    }

    @Test
    void testParseAbsentReturnsEmpty() {
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty(null));
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty(""));
        assertEquals(Optional.empty(), WorldCRUDCommand.parseDifficulty("   "));
    }
}
