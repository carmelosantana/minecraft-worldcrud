# Task 1 report — Vendor pure fractal/terrain/palette classes + preset resolver

## Status: DONE

## Files created

Main (package `org.xpfarm.worldcrud.generators.mandelbrot`):
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/FractalMath.java`
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/TerrainProfile.java`
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/GeodePalette.java`
- `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/MandelbrotParams.java`

Test (same package, under `src/test/...`):
- `FractalMathTest.java` (8 tests)
- `TerrainProfileTest.java` (5 tests)
- `GeodePaletteTest.java` (13 tests)
- `MandelbrotParamsTest.java` (9 tests)

All eight files carry the AGPL-3.0-or-later header copied verbatim from
`IslandBiomeProvider.java`.

## Notably, the brief file itself was missing from this worktree

`.scratch/` is git-tracked in this repo but the task brief
(`.scratch/worldcrud-mandelbrot/sdd/task-1-brief.md`) existed only in the main repo's working
tree, untracked, not yet committed — so it never propagated to this worktree. I copied it in
before starting (`cp` from
`/home/carmelo/Projects/Minecraft/Plugins/worldcrud/.scratch/worldcrud-mandelbrot/sdd/task-1-brief.md`
to the same path here). No repo files were changed by this — flagging only so the controller
knows `.scratch/worldcrud-mandelbrot/sdd/` still needs to be committed/merged somewhere so future
worktrees pick it up automatically.

## Exact public method signatures (Task 2 depends on these)

### `FractalMath` (final surface — everything else trimmed)
```java
public static int mandelbrotEscapeTime(double x, double y)
public static double[] worldToFractal(int worldX, int worldZ, double centerX, double centerY, double zoom, int worldSize)
public static double[] seedToFractalParams(String seedString)
public static int getMaxIterations()
```
Class has a private no-arg constructor (utility class, not instantiable). Package:
`org.xpfarm.worldcrud.generators.mandelbrot`.

### `TerrainProfile` (final class)
```java
public TerrainProfile(int floorY, int surfaceBaseY, int reliefAmplitude, int maxIterations, int bedrockThickness)
public static TerrainProfile defaultProfile()
public int floorY()
public int surfaceBaseY()
public int reliefAmplitude()
public int maxIterations()
public int bedrockThickness()
public int surfaceYFor(int escapeTime)
public int maxSurfaceY()
```
Locked numbers via `defaultProfile()`: floorY=135, surfaceBaseY=153, reliefAmplitude=12,
maxIterations=`FractalMath.getMaxIterations()`=100, bedrockThickness=2, maxSurfaceY()=165.
`fromConfig(FileConfiguration)` was dropped entirely (no config surface).

### `GeodePalette` (final class)
```java
public static final int TIER_DEEP = 0;
public static final int TIER_MEDIUM_DEEP = 1;
public static final int TIER_MEDIUM = 2;
public static final int TIER_SHALLOW = 3;

public static GeodePalette defaults()
public static int tierFor(int escapeTime)
public Material coreFor(int tier)
public Material middleFor(int tier)   // nullable — medium/shallow have no middle material
public Material surfaceFor(int tier)
public Material geodeMaterialAt(int escapeTime, int depthFromTop, int bandHeight)
```
`fromConfig(FileConfiguration)` was dropped and replaced 1:1 with `defaults()`, which returns a
`GeodePalette` over the same locked `DEFAULTS` table (CALCITE/AMETHYST_BLOCK/BUDDING_AMETHYST,
PRISMARINE/PRISMARINE_BRICKS/DARK_PRISMARINE, COPPER_BLOCK/—/OXIDIZED_COPPER,
STONE/—/COBBLESTONE). No-arg private constructor is not public; use `defaults()`.

### `MandelbrotParams` (NEW, final class, immutable value type)
```java
public double centerX()
public double centerY()
public double zoom()
public static MandelbrotParams forParam(String param)
```
`forParam`: case-insensitive match against `classic`/`spiral`/`seahorse`/`elephant` (hardcoded
triples, see brief table); anything else non-blank routes through
`FractalMath.seedToFractalParams(param)`; `null` or blank (via `String.isBlank()`, so
whitespace-only counts as blank too) resolves to the `classic` triple (-0.7, 0.0, 1.0).

## What was trimmed from `FractalMath`

Kept only the four methods Task 2 needs (`mandelbrotEscapeTime`, `worldToFractal`,
`seedToFractalParams`, `getMaxIterations`) plus the two constants they use
(`MAX_ITERATIONS = 100`, `ESCAPE_RADIUS_SQUARED = 4.0`). Dropped entirely, since none is in the
brief's "keep" list and none is needed by the locked Mandelbrot-only generator:
- `mandelbrotSmoothEscapeTime(double, double)` — smooth-coloring variant, unused
- `isInMandelbrotSet(double, double)` — convenience wrapper, unused (Task 2 can call
  `mandelbrotEscapeTime(x, y) == FractalMath.getMaxIterations()` directly if it ever needs this)
- `juliaEscapeTime(double, double, double, double)` — Julia set, out of scope
- `burningShipEscapeTime(double, double)` — Burning Ship fractal, out of scope
- `tricornEscapeTime(double, double)` — Tricorn fractal, out of scope
- `normalizeFractalType(String)` — fractal-type string normalizer, no longer needed since this
  generator is Mandelbrot-only (no type switch)

No enum/switch scaffolding was needed for any of the above since the source used plain string
switches inside the dropped methods themselves — nothing else referenced them.

Also made the class non-instantiable with a private no-arg constructor (source class had no
explicit constructor, i.e. implicit public default — tightened since this is a static-only
utility, harmless / no test depends on instantiability).

## Design notes / deviations from the geobrot source worth flagging

- `TerrainProfile` and `GeodePalette` kept their full accessor surface (`floorY()`,
  `surfaceBaseY()`, etc.; `coreFor`/`middleFor`/`surfaceFor`) even though the brief's "Keep" list
  only named the 2-3 headline methods per class — the brief's own test list needs `floorY()`
  ("floor is Y135") and the tier accessors, and Task 2 will plausibly need them too. Nothing was
  trimmed here beyond `fromConfig`.
- `GeodePalette.defaults()` returns a `GeodePalette` wrapping the shared static `DEFAULTS` array
  directly (no defensive copy) — matches the pattern of `fromConfig` building a fresh array only
  when resolving from config, which is no longer relevant since there's no config to resolve.
  `DEFAULTS` entries are immutable records, so this is safe.
- `MandelbrotParams.forParam` pinned the four preset triples as literal doubles (verbatim from
  the brief's table), not via `FractalMath.seedToFractalParams`. Note the `classic` preset's
  numeric triple (-0.7, 0.0, 1.0) also happens to equal `seedToFractalParams(null)`'s hardcoded
  fallback in geobrot — that's incidental (both are "the default interesting location"), not a
  case of one calling the other.

## `mvn test` tail (full suite, `mvn --batch-mode --no-transfer-progress clean test`)

```
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.FractalMathTest
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in org.xpfarm.worldcrud.generators.mandelbrot.FractalMathTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotParamsTest
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotParamsTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.GeodePaletteTest
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.007 s -- in org.xpfarm.worldcrud.generators.mandelbrot.GeodePaletteTest
[INFO] Running org.xpfarm.worldcrud.generators.mandelbrot.TerrainProfileTest
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.003 s -- in org.xpfarm.worldcrud.generators.mandelbrot.TerrainProfileTest
...
[INFO] Results:
[INFO]
[INFO] Tests run: 193, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

193 = 158 pre-existing (unchanged, all still green) + 35 new (8 + 9 + 13 + 5).

## Verification method for the pinned seed→triple stability test

`FractalMath.seedToFractalParams` hashes with `String.hashCode()` (JLS-specified, deterministic
across JVMs) and simple arithmetic — no external randomness. I independently computed expected
values for two pinned seeds (`"mandelbrot-pin-1"`, `"mandelbrot-pin-2"`) with a standalone Java
snippet running the exact vendored formula, confirmed the hash codes and resulting triples, then
hardcoded those exact doubles into `FractalMathTest.seedToFractalParamsIsPinnedForKnownSeeds()`.

## Concerns for the controller

1. `.scratch/worldcrud-mandelbrot/sdd/` (this report + the task brief) is still untracked in both
   the main repo and this worktree — needs a commit/merge step somewhere in the SDD flow so it
   isn't lost and so later worktrees see it without manual copying.
2. None of the vendored/new code is wired into WorldCRUD yet (no enum entry, no chunk generator,
   no listener) — that's explicitly out of scope per the task brief ("You are not modifying any
   existing WorldCRUD file in this task").
