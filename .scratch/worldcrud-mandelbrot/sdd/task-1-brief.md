# Task 1 — Vendor pure fractal/terrain/palette classes + preset resolver (server-free, TDD)

You are implementing part of WorldCRUD's new **MANDELBROT** creative-world type (v1.5.0). This task
vendors geobrot's four *pure, server-free* pieces into WorldCRUD's tree and adds a new preset/seed
resolver. **No Bukkit runtime is involved** (only the `org.bukkit.Material` enum, which is
test-safe — geobrot already unit-tests it). Follow TDD strictly: write each test first, watch it
fail, implement the minimum, watch it pass.

## Non-negotiables (WorldCRUD house contract)
- Java 25, Paper `26.1.2` build 74, Maven group `org.xpfarm`.
- Every new `.java` file (main and test) gets an **AGPL-3.0-or-later license header** matching the
  style already used in this repo's newer files — copy the header block verbatim from
  `src/main/java/org/xpfarm/worldcrud/generators/IslandBiomeProvider.java` (read it first).
- Package for all files in this task:
  `org.xpfarm.worldcrud.generators.mandelbrot`
  (directory `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/`, tests under
  `src/test/java/org/xpfarm/worldcrud/generators/mandelbrot/`).
- **Tests are written WITH the code, not after.** A return without tests is re-dispatched.

## Source to vendor from (read-only geobrot clone)
`/home/carmelo/Projects/Minecraft/Plugins/geobrot/src/main/java/org/xpfarm/geobrot/`
- `utils/FractalMath.java`
- `worlds/TerrainProfile.java`
- `worlds/GeodePalette.java`
Also read geobrot's existing tests to adapt them:
`/home/carmelo/Projects/Minecraft/Plugins/geobrot/src/test/java/org/xpfarm/geobrot/` — look for
`FractalMathTest`, `TerrainProfileTest`, `GeodePaletteTest`, and any preset-resolver test
(`PresetResolverTest`).

## What to produce

### 1. `FractalMath.java` (vendored, trimmed)
Copy `utils/FractalMath.java`. **Keep** these methods (verify names/signatures against the source):
- `mandelbrotEscapeTime(...)` (geobrot ~`:28-51`)
- `worldToFractal(...)` (~`:107-118`)
- `seedToFractalParams(...)` (~`:126-143`) — turns a free seed string into a `(centerX, centerY, zoom)` triple
- `getMaxIterations()` (~`:150-152`)
**Trim** the unused fractal variants that are out of scope (Julia / Burning Ship / Tricorn /
`normalizeFractalType` and any enum/switch they need). If trimming a method would cascade into
keeping half the file, prefer keeping a small private helper over a messy partial delete — but the
public surface above is all that Task 2 will call. Re-point the package declaration to
`...generators.mandelbrot`.

### 2. `TerrainProfile.java` (vendored, config stripped)
Copy `worlds/TerrainProfile.java`. **Drop `fromConfig(...)`** (~`:74-81`) entirely — WorldCRUD has
**no config surface** for this generator (locked decision). **Keep**:
- `defaultProfile()` factory (~`:62-66`)
- `surfaceYFor(...)` (~`:107-109`)
- `maxSurfaceY()` (~`:115-117`)
The locked terrain model these encode: floor **Y135**, surface `153 + round(12·E/MAX)` (in-set
surface ~Y165), gentle ~12-block relief. Do not retune values — copy them verbatim.

### 3. `GeodePalette.java` (vendored, config stripped)
Copy `worlds/GeodePalette.java`. **Drop `fromConfig(...)`** (~`:65-80`). Expose a **`defaults()`**
factory built over the existing `DEFAULTS` table (~`:42-47`). **Keep**:
- `tierFor(...)` (~`:95-105`)
- `geodeMaterialAt(...)` (~`:131-142`)
The 4-tier geode materials + sub-layering are the locked model — copy the `DEFAULTS` values verbatim.

### 4. `MandelbrotParams.java` (NEW — the in-tree replacement for geobrot's config-driven preset resolver)
A small immutable value type holding `(centerX, centerY, zoom)` (doubles) plus a **pure static
resolver** `forParam(String param)`:
- Match a **preset name case-insensitively** → its hardcoded triple:

  | preset | centerX | centerY | zoom |
  |---|---|---|---|
  | `classic`  | -0.7     | 0.0     | 1.0 |
  | `spiral`   | -0.16    | 1.038   | 0.8 |
  | `seahorse` | -0.74529 | 0.11307 | 1.5 |
  | `elephant` | 0.25     | 0.0     | 1.2 |

- Otherwise treat `param` as a **free seed** → `FractalMath.seedToFractalParams(param)`.
- Blank / null / absent → **`classic`**.
This mirrors geobrot's `FractalWorldManager.resolveFractalParams` (which read the same values from
`config.yml` presets) but with the values hardcoded. Expose accessors Task 2 needs (`centerX()`,
`centerY()`, `zoom()` or equivalent — match whatever `MandelbrotChunkGenerator` will consume; keep
it simple and immutable).

## Tests (write first, TDD)
Adapt geobrot's tests where they exist; add `MandelbrotParamsTest`:
- `FractalMathTest` — escape-time monotonicity/boundedness on known points (interior point → max
  iterations; a point well outside → low escape count), `worldToFractal` mapping, and
  `seedToFractalParams` **determinism** (same seed → same triple; different seeds → generally
  different) and **stability** (a couple of pinned seed→triple values so a future refactor can't
  silently drift the mapping).
- `TerrainProfileTest` — `surfaceYFor` at escape=0 → floor-ish; at escape=MAX → ~Y165; monotonic in
  between; `maxSurfaceY()` == the value at MAX; floor is **Y135**.
- `GeodePaletteTest` — `tierFor` boundaries across the 4 tiers; `geodeMaterialAt` returns the
  expected `Material` per tier/sub-layer; `defaults()` is populated.
- `MandelbrotParamsTest` — each of the 4 presets resolves to its exact triple (case-insensitive:
  `SPIRAL`, `Spiral`, `spiral` all match); a non-preset string routes through
  `seedToFractalParams` and is deterministic; blank/null → `classic`'s triple.

## Verify before you report
Run `mvn --batch-mode --no-transfer-progress test` (or `clean test`) and confirm **BUILD SUCCESS**
with your new tests passing and the pre-existing 158 tests still green. Do NOT run the runtime
harness — that is a later controller-owned step.

## Report (write full detail to your report file; return only status + commits + 1-line test summary + concerns)
Include: files created, the exact public method signatures on each vendored class (Task 2 depends on
these — list them precisely), what you trimmed from `FractalMath`, and the `mvn test` tail showing
the test counts.
