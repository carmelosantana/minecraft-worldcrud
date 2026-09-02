package org.xpfarm.worldcrud;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class WorldTypesTest {

    @Test
    void testParseRecognizedTypes() {
        assertEquals(Optional.of(WorldTypes.NORMAL), WorldTypes.parse("NORMAL"));
        assertEquals(Optional.of(WorldTypes.SKYBLOCK_CLASSIC), WorldTypes.parse("SKYBLOCK_CLASSIC"));
        assertEquals(Optional.of(WorldTypes.FLAT), WorldTypes.parse("FLAT"));
        assertEquals(Optional.of(WorldTypes.SKYBLOCK_ISLAND), WorldTypes.parse("SKYBLOCK_ISLAND"));
        assertEquals(Optional.of(WorldTypes.MANDELBROT), WorldTypes.parse("MANDELBROT"));
    }

    @Test
    void testParseIsCaseInsensitive() {
        assertEquals(Optional.of(WorldTypes.NORMAL), WorldTypes.parse("normal"));
        assertEquals(Optional.of(WorldTypes.SKYBLOCK_CLASSIC), WorldTypes.parse("skyblock_classic"));
        assertEquals(Optional.of(WorldTypes.FLAT), WorldTypes.parse("flat"));
        assertEquals(Optional.of(WorldTypes.SKYBLOCK_ISLAND), WorldTypes.parse("skyblock_island"));
        assertEquals(Optional.of(WorldTypes.MANDELBROT), WorldTypes.parse("mandelbrot"));
    }

    @Test
    void testParseUnrecognizedReturnsEmpty() {
        assertEquals(Optional.empty(), WorldTypes.parse("VOID"));
        assertEquals(Optional.empty(), WorldTypes.parse("ISLAND"));
        assertEquals(Optional.empty(), WorldTypes.parse("INVALID"));
    }

    @Test
    void testParseAbsentReturnsEmpty() {
        assertEquals(Optional.empty(), WorldTypes.parse(null));
        assertEquals(Optional.empty(), WorldTypes.parse(""));
        assertEquals(Optional.empty(), WorldTypes.parse("   "));
    }

    @Test
    void testGetValidTypes() {
        String[] validTypes = WorldTypes.getValidTypes();
        assertNotNull(validTypes);
        assertEquals(5, validTypes.length);
        assertTrue(containsValue(validTypes, "NORMAL"));
        assertTrue(containsValue(validTypes, "SKYBLOCK_CLASSIC"));
        assertTrue(containsValue(validTypes, "FLAT"));
        assertTrue(containsValue(validTypes, "SKYBLOCK_ISLAND"));
        assertTrue(containsValue(validTypes, "MANDELBROT"));
    }

    private boolean containsValue(String[] array, String value) {
        for (String item : array) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void testParseCreateArgSplitsTypeAndParam() {
        WorldTypes.CreateArg parsed = WorldTypes.parseCreateArg("mandelbrot:spiral").orElseThrow();
        assertEquals(WorldTypes.MANDELBROT, parsed.type());
        assertEquals("spiral", parsed.param());
    }

    @Test
    void testParseCreateArgBareTypeYieldsEmptyParam() {
        WorldTypes.CreateArg parsed = WorldTypes.parseCreateArg("mandelbrot").orElseThrow();
        assertEquals(WorldTypes.MANDELBROT, parsed.type());
        assertEquals("", parsed.param());
    }

    @Test
    void testParseCreateArgTypeHeadIsCaseInsensitiveParamVerbatim() {
        WorldTypes.CreateArg parsed = WorldTypes.parseCreateArg("MANDELBROT:Seahorse").orElseThrow();
        assertEquals(WorldTypes.MANDELBROT, parsed.type());
        assertEquals("Seahorse", parsed.param());
    }

    @Test
    void testParseCreateArgOtherTypesHaveNoColon() {
        WorldTypes.CreateArg parsed = WorldTypes.parseCreateArg("flat").orElseThrow();
        assertEquals(WorldTypes.FLAT, parsed.type());
        assertEquals("", parsed.param());
    }

    @Test
    void testParseCreateArgUnknownTypeIsEmpty() {
        assertEquals(Optional.empty(), WorldTypes.parseCreateArg("bogus"));
    }

    @Test
    void testParseCreateArgAbsentIsEmpty() {
        assertEquals(Optional.empty(), WorldTypes.parseCreateArg(null));
        assertEquals(Optional.empty(), WorldTypes.parseCreateArg(""));
    }
}
