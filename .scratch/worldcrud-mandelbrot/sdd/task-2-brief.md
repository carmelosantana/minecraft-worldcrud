# Task 2 — MandelbrotChunkGenerator + MandelbrotBiomeProvider (adapt geobrot generator, TDD)

Implement the WorldCRUD Mandelbrot chunk generator by adapting geobrot's `MandelbrotGenerator` into
the WorldCRUD house idiom. Task 1 already vendored the pure pieces this consumes. Follow TDD.

## Non-negotiables (house contract)
- Java 25, Paper `26.1.2` build 74, group `org.xpfarm`, `api-version '26.1'`.
- Package: `org.xpfarm.worldcrud.generators.mandelbrot` (same as Task 1). Directory
  `src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/`, tests under `src/test/...`.
- AGPL-3.0-or-later header on every new `.java` (main + test), verbatim from
  `generators/IslandBiomeProvider.java`.
- Tests written WITH the code. `source ~/.sdkman/bin/sdkman-init.sh` before `mvn`.
- **Geyser/Floodgate/ViaVersion safety:** this is a pure world-generation change with **no
  player-facing input surface** (no chat, forms, inventory, or protocol assumptions) — generation is
  identity- and protocol-agnostic, identical for Java / Floodgate-linked / ViaVersion-bridged
  clients. State this explicitly in your report.

## Task 1 API you build on (already in the tree, exact signatures)
```java
// MandelbrotParams (immutable)
public double centerX(); public double centerY(); public double zoom();
public static MandelbrotParams forParam(String param);   // preset|seed|blank→classic(-0.7,0,1.0)

// FractalMath (static util)
public static int mandelbrotEscapeTime(double x, double y);
public static double[] worldToFractal(int worldX, int worldZ, double centerX, double centerY, double zoom, int worldSize);
public static int getMaxIterations();                    // 100

// TerrainProfile
public static TerrainProfile defaultProfile();           // floorY=135, surfaceBaseY=153, relief=12, maxIter=100, bedrock=2
public int floorY(); public int bedrockThickness(); public int maxIterations();
public int surfaceYFor(int escapeTime);                  // 153+round(12*E/MAX); ==165 at E=100
public int maxSurfaceY();                                // 165

// GeodePalette
public static GeodePalette defaults();
public Material geodeMaterialAt(int escapeTime, int depthFromTop, int bandHeight);
```

## Source to adapt from (read it)
`/home/carmelo/Projects/Minecraft/Plugins/geobrot/src/main/java/org/xpfarm/geobrot/worlds/MandelbrotGenerator.java`
Preserve its column model **verbatim** — these are locked and already vendored/consumed via Task 1:
- `FRACTAL_WORLD_SIZE = 512` constant and the `fractalCoordsFor(worldX, worldZ)` re-centering
  (`worldX + 512/2`, `worldZ + 512/2`, then `worldToFractal(..., FRACTAL_WORLD_SIZE)`) so **world
  origin == fractal center**. Keep exactly.
- `columnMaterialAt(y, surfaceY, escapeTime)` — below floor / above surface → AIR; bottom
  `bedrockThickness` above floor → BEDROCK; `y==surfaceY` → GRASS_BLOCK; `surfaceY-3..surfaceY-1` →
  DIRT; the band below → `palette.geodeMaterialAt(escapeTime, depthFromTop, bandHeight)` with
  `gTop=surfaceY-4`, `bandHeight = gTop-(floorY+bedrockThickness)+1`, `depthFromTop = gTop-y`. Keep
  exactly.
- `generateColumn` / `generateNoise` scan `floor..surface` and never set AIR. Keep exactly.

## Adaptations (the deltas — recon §4c)

### A. `MandelbrotChunkGenerator` (adapted class)
1. **Flip vanilla phases OFF** to match the house idiom and avoid the vanilla-stone-column leak that
   `FlatChunkGenerator.java:64-69` documents. geobrot returns `true` from `shouldGenerateNoise()`
   (`:204-207`) and `shouldGenerateSurface()` (`:209-212`) — **both must return `false`** here. Keep
   `shouldGenerateCaves()`/`shouldGenerateDecorations()`/`shouldGenerateStructures()` = **false** and
   `shouldGenerateMobs()` = **true** (unchanged from geobrot). The generator is fully self-contained
   (it places its own bedrock/dirt/grass/geode and leaves void as AIR), so leaving vanilla noise on
   would leak stone below the Y135 floor.
2. **Constructor + factory:**
   - `MandelbrotChunkGenerator(MandelbrotParams params, TerrainProfile profile, GeodePalette palette)`
     (store centerX/centerY/zoom from `params`, or store the params object — your call; keep
     `fractalCoordsFor` reading centerX/centerY/zoom).
   - `public static MandelbrotChunkGenerator forParam(String param)` →
     `new MandelbrotChunkGenerator(MandelbrotParams.forParam(param), TerrainProfile.defaultProfile(), GeodePalette.defaults())`.
   - A **no-arg constructor** for a bare `MANDELBROT` id → **classic** (i.e. delegate to
     `MandelbrotParams.forParam(null)` = classic `(-0.7, 0, 1.0)`).
     ⚠️ Do NOT copy geobrot's no-arg default `(0.0, 0.0, 1.0)` — that is geobrot's origin default and
     is NOT classic. Bare `MANDELBROT` must be **classic**.
   - **Drop** geobrot's `GeodePalette.fromConfig(new YamlConfiguration())` wiring — use
     `GeodePalette.defaults()` / `TerrainProfile.defaultProfile()`.
3. **Named biome provider:** replace geobrot's anonymous inline `BiomeProvider` (`:237-253`) with a
   named `MandelbrotBiomeProvider` (see B) returned from `getDefaultBiomeProvider(WorldInfo)`.
4. **Add `getFixedSpawnLocation(WorldInfo, Random)`** (geobrot has none on the generator). Return a
   safe point on the solid surface at the world origin: compute the origin column's surface from the
   generator's own params —
   `int e = FractalMath.mandelbrotEscapeTime(fractalCoordsFor(0,0)[0], fractalCoordsFor(0,0)[1]);`
   `int surfaceY = profile.surfaceYFor(e);`
   `return new Location(world, 0.5, surfaceY + 1, 0.5);`
   (Import `org.bukkit.Location`. `WorldInfo` is not a `World`; use the `Location(World, ...)`
   constructor with the `World` you can obtain, or the `Location` overload the other WorldCRUD
   generators use in their `getFixedSpawnLocation` — check `IslandSkyblockGenerator.getFixedSpawnLocation`
   and `FlatChunkGenerator.getFixedSpawnLocation` for the exact signature/return the house uses and
   match it.) If obtaining a `World` cleanly is awkward, `maxSurfaceY() + 2` at `(0.5, y, 0.5)` is an
   acceptable simpler fallback — match the house pattern first.
5. **Keep** the standalone `findSpawnLocation`/`findSafeLocationAt` helpers only if trivially useful;
   they are not required by WorldCRUD's create path — dropping them is fine (simpler is better).
   Drop the `getCenterX/Y/Zoom` config getters unless a test needs them.

### B. `MandelbrotBiomeProvider` (new named class)
Mirror `generators/IslandBiomeProvider.java`: a top-level `extends org.bukkit.generator.BiomeProvider`
returning `Biome.PLAINS` from both `getBiome(WorldInfo,x,y,z)` and `getBiomes(WorldInfo)`. **Key
rule:** reference `Biome` constants **only inside method bodies**, never in static initializers
(Biome needs a running registry absent in unit tests).

## Tests (write first, TDD). Reuse the `FakeChunkData` pattern in
`src/test/java/org/xpfarm/worldcrud/generators/IslandSkyblockGeneratorTest.java` (read it — it calls
`generator.generateNoise(null, new Random(0), cx, cz, fakeChunkData)`; WorldInfo is unused by
generateNoise so `null` is fine).

`MandelbrotChunkGeneratorTest`:
1. **Flag lock** (regression guard, mirrors the 1.4.0 SKYBLOCK_ISLAND test): assert
   `shouldGenerateNoise()==false`, `shouldGenerateSurface()==false`, `shouldGenerateCaves()==false`,
   `shouldGenerateDecorations()==false`, `shouldGenerateStructures()==false`, `shouldGenerateMobs()==true`.
   This is the guard against the vanilla-stone leak returning.
2. **Column stack at the in-set origin** (classic generator, chunk 0,0, local col 0,0 = world 0,0
   which is in-set → surfaceY 165): assert GRASS_BLOCK at 165; DIRT at 162,163,164; a geode-band
   material (non-AIR, from the palette) between; BEDROCK at floor 135..136; **AIR below 135 and above
   165** (void). No block placed below the floor.
3. **`fractalCoordsFor` centering:** world origin maps to the fractal center — assert
   `fractalCoordsFor(0,0)` ≈ `(centerX, centerY)` of the generator's params (classic: ≈ -0.7, 0.0)
   within a small epsilon, proving the +256 re-centering is intact.
4. **Determinism:** the same column resolves to the same surfaceY / material across two calls (pure).
5. (Optional) `columnMaterialAt` direct boundary tests if you keep it package-private — cleaner than
   scanning the fake chunk for every case.

Do **not** unit-test `MandelbrotBiomeProvider.getBiome`'s returned `Biome` value (needs a live
registry) or `getFixedSpawnLocation` against a live `World` — those are covered by gate-7a runtime
verify. Testing that the biome provider **class loads** (no static-init Biome reference) is fine.

## Verify before reporting
`mvn --batch-mode --no-transfer-progress clean test` → BUILD SUCCESS, your new tests green,
prior 193 still green. Do NOT run the runtime harness.

## Report (full detail to `.scratch/worldcrud-mandelbrot/sdd/task-2-report.md`; return only status + commits + 1-line test summary + concerns)
Include: the generator's exact public constructors + `forParam` signature (Task 3 wires
`MandelbrotChunkGenerator.forParam(param)` into `WorldGenerators.attach`), the `getFixedSpawnLocation`
signature you matched, the Geyser/Floodgate/ViaVersion safety statement, and the `mvn test` tail.
