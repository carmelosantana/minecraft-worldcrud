# Task 2 report — MandelbrotChunkGenerator + MandelbrotBiomeProvider

**Status:** DONE
**Commit:** 4068962 — `feat(mandelbrot): adapt MandelbrotChunkGenerator + named MandelbrotBiomeProvider (TDD)`
(on top of Task 1's d034fcd, on branch `claude/eager-jennings-6a9954`)

## Files added
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/MandelbrotChunkGenerator.java`
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/MandelbrotBiomeProvider.java`
- `src/test/java/org/xpfarm/worldcrud/generators/mandelbrot/MandelbrotChunkGeneratorTest.java`
- `src/test/java/org/xpfarm/worldcrud/generators/mandelbrot/MandelbrotBiomeProviderTest.java`

## Public API for Task 3 to wire

```java
package org.xpfarm.worldcrud.generators.mandelbrot;

public final class MandelbrotChunkGenerator extends org.bukkit.generator.ChunkGenerator {

    // Explicit-parts constructor.
    public MandelbrotChunkGenerator(MandelbrotParams params, TerrainProfile profile, GeodePalette palette);

    // Bare/no-arg constructor -- resolves to the CLASSIC preset (-0.7, 0, 1.0) via
    // MandelbrotParams.forParam(null). Deliberately NOT geobrot's own no-arg default of
    // (0.0, 0.0, 1.0) -- that is geobrot's origin default and is a different point, not classic.
    public MandelbrotChunkGenerator();

    // Task 3's entry point: resolve a /mandel-style create argument (preset name, seed, or
    // blank/null) to a fully configured generator using the locked TerrainProfile.defaultProfile()
    // and GeodePalette.defaults() (WorldCRUD has no config surface for either).
    public static MandelbrotChunkGenerator forParam(String param);
}
```

Task 3 wires `MandelbrotChunkGenerator.forParam(param)` into `WorldGenerators.attach` exactly as
described in the brief -- no other constructor call is needed at the wiring site; the no-arg
constructor exists for a bare `MANDELBROT` world id and is equivalent to `forParam(null)` /
`forParam("")`.

```java
public final class MandelbrotBiomeProvider extends org.bukkit.generator.BiomeProvider {
    // getBiome(WorldInfo, x, y, z) and getBiomes(WorldInfo) both return Biome.PLAINS.
    // No public constructor beyond the implicit no-arg one; instantiate with `new MandelbrotBiomeProvider()`.
}
```

`MandelbrotChunkGenerator.getDefaultBiomeProvider(WorldInfo)` already returns
`new MandelbrotBiomeProvider()` -- Task 3 does not need to touch biome wiring separately.

## `getFixedSpawnLocation` signature matched

```java
@Override
public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random)
```

This is the signature used by both `IslandSkyblockGenerator.getFixedSpawnLocation` and
`FlatChunkGenerator.getFixedSpawnLocation` in the existing WorldCRUD tree (i.e. the
`ChunkGenerator` base-class override with a live `World`, not `WorldInfo`) -- confirmed by reading
both files directly rather than guessing. Implementation:

```java
@Override
public Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
    double[] fractal = fractalCoordsFor(0, 0);
    int escapeTime = FractalMath.mandelbrotEscapeTime(fractal[0], fractal[1]);
    int surfaceY = profile.surfaceYFor(escapeTime);
    return new Location(world, 0.5, surfaceY + 1, 0.5);
}
```

For the classic preset this resolves to `(0.5, 166, 0.5)` (origin escape-time 100 == in-set,
`surfaceYFor(100) == 165`, spawn one block above). Not unit-tested against a live `World` per the
brief -- covered at gate-7a runtime verify instead.

## Geyser / Floodgate / ViaVersion safety statement

This task is a pure world-generation change with no player-facing input surface: no chat prompts,
no forms/GUI, no inventory interaction, and no protocol-version assumptions anywhere in
`MandelbrotChunkGenerator` or `MandelbrotBiomeProvider`. Both classes only implement
`ChunkGenerator`/`BiomeProvider` callbacks that Paper invokes server-side during chunk generation,
driven purely by `(chunkX, chunkZ)` / `(x, y, z)` integer coordinates and the immutable
`MandelbrotParams`/`TerrainProfile`/`GeodePalette` state -- there is no code path that branches on
client type, protocol version, or player identity. Generation output is therefore byte-identical
regardless of whether the requesting/observing client is vanilla Java, a Floodgate-linked Bedrock
player, or a ViaVersion-bridged older-protocol Java client. No new command surface, chat input, or
inventory UI was added in this task (that remains out of scope until Task 3's command wiring, which
this task does not touch).

## Design notes / deltas taken exactly as specified in the brief

- `shouldGenerateNoise()` / `shouldGenerateSurface()` flipped to `false` (geobrot had both `true`,
  which is the vanilla-stone-leak bug the brief calls out). `shouldGenerateCaves()` /
  `shouldGenerateDecorations()` / `shouldGenerateStructures()` stay `false`;
  `shouldGenerateMobs()` stays `true` -- all unchanged from geobrot.
- `fractalCoordsFor(int, int)`, `columnMaterialAt(int, int, int)`, and the private
  `generateColumn(...)` scan/AIR-skip logic were kept byte-for-byte equivalent to geobrot's
  original (`FRACTAL_WORLD_SIZE = 512`, `+256` re-centering, floor/bedrock/grass/dirt/geode-band
  rules). Both are package-private (`fractalCoordsFor`, `columnMaterialAt`) exactly as in geobrot,
  which is what lets the test suite exercise them directly/indirectly without a live server.
- Dropped from geobrot: the `getCenterX/Y/Zoom` config getters, `findSpawnLocation`/
  `findSafeLocationAt` (superseded by `getFixedSpawnLocation`), and the
  `GeodePalette.fromConfig(new YamlConfiguration())` wiring (replaced by `GeodePalette.defaults()`
  / `TerrainProfile.defaultProfile()`, matching Task 1's config-stripped classes).
- Replaced geobrot's anonymous inline `BiomeProvider` with the named top-level
  `MandelbrotBiomeProvider`, mirroring `IslandBiomeProvider`'s pattern of referencing `Biome`
  constants only inside method bodies (never in a static initializer), so the class loads cleanly
  under the server-free unit test JVM (no live biome registry).

## Tests written (TDD: RED confirmed before GREEN)

`MandelbrotChunkGeneratorTest` (6 tests), via the same hand-rolled `FakeChunkData` pattern used in
`IslandSkyblockGeneratorTest`:
1. `generatorDisablesVanillaNoiseAndExtraPassesButAllowsMobs` -- the flag-lock regression guard.
2. `classicOriginColumnIsGrassOverDirtOverGeodeOverBedrockOverVoid` -- full column stack at world
   (0,0) for the classic preset: GRASS_BLOCK@165, DIRT@162-164, a non-AIR/non-dirt/non-grass/
   non-bedrock geode material at 140, BEDROCK@135-136, AIR@134 (below floor) and AIR@166 (above
   surface).
3. `fractalCoordsForCentersWorldOriginOnParamsCenter` -- `fractalCoordsFor(0,0)` ≈
   `(-0.7, 0.0)` within `1e-9`, proving the +256 re-centering is intact.
4. `columnResolutionIsDeterministicAcrossCalls` -- two independent `generateNoise` calls on chunk
   (0,0) produce byte-identical block maps across the full 16×16×(130..170) scan range.
5. `bareGeneratorResolvesToClassicPresetNotGeobrotOriginDefault` -- **the critical correctness
   trap**: `new MandelbrotChunkGenerator()` resolves to `(-0.7, 0.0)`, not geobrot's `(0.0, 0.0)`.
6. `forParamWithPresetNameResolvesDifferentCenter` -- `forParam("elephant")` resolves to
   `(0.25, 0.0)`, proving the factory actually threads the param through.

`MandelbrotBiomeProviderTest` (1 test): `classLoadsAndConstructsWithoutTouchingBiomeRegistry` --
instantiates the provider and asserts it's a `BiomeProvider`, proving the class loads with no
static-init `Biome` reference. Per the brief, `getBiome`'s returned value and
`getFixedSpawnLocation` against a live `World` are intentionally *not* unit-tested here; both are
covered by gate-7a runtime verify.

RED was confirmed first: running the full new test class set against the pre-implementation tree
failed to *compile* (`cannot find symbol: class MandelbrotChunkGenerator` /
`MandelbrotBiomeProvider`) -- the expected failure mode before either production class existed.

## `mvn test` tail (full suite, after implementation)

```
$ source ~/.sdkman/bin/sdkman-init.sh && mvn --batch-mode --no-transfer-progress clean test

...
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotBiomeProviderTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.001 s -- in org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotBiomeProviderTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.FractalMathTest
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.006 s -- in org.xpfarm.worldcrud.generators.mandelbrot.FractalMathTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.TerrainProfileTest
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.003 s -- in org.xpfarm.worldcrud.generators.mandelbrot.TerrainProfileTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGeneratorTest
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.015 s -- in org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGeneratorTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotParamsTest
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotParamsTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.GeodePaletteTest
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.009 s -- in org.xpfarm.worldcrud.generators.mandelbrot.GeodePaletteTest
...
[INFO] Results:
[INFO]
[INFO] Tests run: 200, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

200 total (193 prior + 7 new), all green. Runtime harness (gate-7a) was **not** run, per the brief.

## Concerns / notes for Task 3

- No enum/command/`WorldGenerators` wiring was touched, as instructed -- Task 3 owns that.
- `.scratch/worldcrud-mandelbrot/sdd/task-1-*.md` were already untracked in the working tree before
  this task started (Task 1 apparently didn't commit its own scratch report); this task's commit
  only includes the four new/changed `.java` files, not the `.scratch/` directory, to stay
  consistent with that precedent. This report file itself is left on disk but not committed.
- `MandelbrotChunkGenerator` stores the `MandelbrotParams` object directly (rather than unpacking
  centerX/centerY/zoom into three fields) and reads `params.centerX()/centerY()/zoom()` inside
  `fractalCoordsFor` -- the brief allowed either approach ("store centerX/centerY/zoom from
  `params`, or store the params object — your call").
