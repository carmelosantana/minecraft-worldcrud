package org.xpfarm.worldcrud.generators;

import org.junit.jupiter.api.Test;
import org.xpfarm.worldcrud.WorldTypes;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldGeneratorsTest {

    @Test
    void idForMandelbrotBareIsClassicId() {
        assertEquals("MANDELBROT", WorldGenerators.idFor(WorldTypes.MANDELBROT));
    }

    @Test
    void idForMandelbrotWithParamAppendsColonParam() {
        assertEquals("MANDELBROT:seahorse", WorldGenerators.idFor(WorldTypes.MANDELBROT, "seahorse"));
    }

    @Test
    void idForMandelbrotWithBlankOrNullParamIsBareId() {
        assertEquals("MANDELBROT", WorldGenerators.idFor(WorldTypes.MANDELBROT, ""));
        assertEquals("MANDELBROT", WorldGenerators.idFor(WorldTypes.MANDELBROT, null));
    }

    @Test
    void idForNonMandelbrotIgnoresParam() {
        assertEquals("FLAT", WorldGenerators.idFor(WorldTypes.FLAT, "x"));
    }

    @Test
    void splitIdSeparatesHeadAndParamOnFirstColon() {
        WorldGenerators.SplitId split = WorldGenerators.splitId("MANDELBROT:seahorse");
        assertEquals("MANDELBROT", split.head());
        assertEquals("seahorse", split.param());
    }

    @Test
    void splitIdWithNoColonYieldsEmptyParam() {
        WorldGenerators.SplitId split = WorldGenerators.splitId("FLAT");
        assertEquals("FLAT", split.head());
        assertEquals("", split.param());
    }

    @Test
    void idForThenSplitIdRoundTripsMandelbrotPreset() {
        String id = WorldGenerators.idFor(WorldTypes.MANDELBROT, "seahorse");
        WorldGenerators.SplitId split = WorldGenerators.splitId(id);
        assertEquals("MANDELBROT", split.head());
        assertEquals("seahorse", split.param());
    }
}
