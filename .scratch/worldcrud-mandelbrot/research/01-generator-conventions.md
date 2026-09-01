# Recon: WorldCRUD generator conventions (for vendoring MANDELBROT)

Research for issue [01-generator-conventions-recon](../issues/01-generator-conventions-recon.md).
Read-only study of WorldCRUD v1.4.0 source + geobrot v0.2.0 source. Every claim below cites
`file:line` in the actual source (primary sources — no secondary docs).

Paths are relative to each plugin's repo root:
- WorldCRUD: `/home/carmelo/Projects/Minecraft/Plugins/worldcrud/`
- geobrot: `/home/carmelo/Projects/Minecraft/Plugins/geobrot/`

---

## 1. The house `ChunkGenerator` pattern

WorldCRUD has two distinct generator styles. The **self-contained** style is the one the
vendored Mandelbrot generator must follow; the older skyblock base class is the counter-example
that documents *why*.

### 1a. Self-contained style (the target idiom) — `FlatChunkGenerator`, `IslandSkyblockGenerator`

Both extend `org.bukkit.generator.ChunkGenerator` directly, place **every** block in
`generateNoise`, and turn **all** vanilla generation phases OFF:

- `FlatChunkGenerator` (`src/main/java/org/xpfarm/worldcrud/generators/FlatChunkGenerator.java`):
  - overrides `generateNoise` only for block placement (`:46-61`)
  - `shouldGenerateNoise()==false` (`:63-70`), `shouldGenerateSurface()==false` (`:72-75`),
    `shouldGenerateBedrock()==false` (`:77-80`), `shouldGenerateCaves()==false` (`:82-85`),
    `shouldGenerateDecorations()==false` (`:87-90`), `shouldGenerateStructures()==false` (`:92-95`)
  - `getFixedSpawnLocation` returns a point anchored to `world.getMinHeight()` (`:102-106`)
  - **Load-bearing comment** at `:64-69`: `shouldGenerateNoise()` MUST be false — when true, Paper
    runs vanilla noise (a full stone column to sea level) *in addition to* the generator, leaving
    vanilla stone standing above the custom blocks.
- `IslandSkyblockGenerator` (`generators/IslandSkyblockGenerator.java`):
  - same all-phases-false shape (`:102-133`), block placement in `generateNoise` (`:55-93`)
  - overrides `shouldGenerateMobs()==true` (`:135-138`)
  - `getFixedSpawnLocation` (`:140-143`)
  - **biome wiring** via `getDefaultBiomeProvider(WorldInfo)` returning a named provider (`:145-148`)
  - class doc `:29-38` explicitly says it extends `ChunkGenerator` directly (NOT the skyblock base)
    precisely because the base returns `shouldGenerateNoise()==true` and leaks a stone column.

### 1b. Legacy base-class style (do NOT copy) — `SkyblockGenerator` + `ClassicSkyblockGenerator`

`SkyblockGenerator` (`generators/SkyblockGenerator.java`) is an abstract base with
`shouldGenerateNoise()==true` (`:48-51`) and a `generateNoise` that only fills the spawn chunk
(`:29-36`). `ClassicSkyblockGenerator` extends it (`:14`). This is the pattern the newer
generators were written to *avoid*; the Mandelbrot generator should follow §1a, not this.

### 1c. Biome provider idiom — `IslandBiomeProvider` (the pattern to re-express geobrot's PLAINS in)

`generators/IslandBiomeProvider.java` is a **named top-level class** extending
`org.bukkit.generator.BiomeProvider`:
- overrides `getBiome(WorldInfo, x, y, z)` (`:33-41`) and `getBiomes(WorldInfo)` (`:43-46`)
- returned from the generator's `getDefaultBiomeProvider` (`IslandSkyblockGenerator:145-148`)
- **key rule** (`IslandBiomeProvider:26-30`): `Biome` constants are referenced only *inside method
  bodies*, never in static initializers, because `Biome` needs a running registry not present in
  server-free unit tests. Geobrot's provider already obeys this incidentally (it returns
  `Biome.PLAINS` inside the method), so re-expressing it is mechanical.

Geobrot's equivalent (`MandelbrotGenerator.java:237-253`) is an **anonymous inline**
`BiomeProvider` returning `Biome.PLAINS` from both methods. **Adaptation:** lift it into a named
`MandelbrotBiomeProvider` class (mirroring `IslandBiomeProvider`) returned from
`getDefaultBiomeProvider`. Trivial — single biome, no geometry delegation needed.

### House-pattern summary for the vendored generator
| Aspect | House idiom (§1a) | geobrot's current generator | Action |
|---|---|---|---|
| base class | `extends ChunkGenerator` | `extends ChunkGenerator` | keep |
| block placement | all in `generateNoise` | all in `generateNoise` (`:65-86`) | keep |
| `shouldGenerateNoise` | **false** | **true** (`:204-207`) | **flip to false** (see §4c) |
| `shouldGenerateSurface` | false | **true** (`:209-212`) | **flip to false** |
| caves/decorations/structures | false | false (`:214-232`) | keep |
| `shouldGenerateMobs` | true | true (`:224-227`) | keep |
| biome provider | named class via `getDefaultBiomeProvider` | anonymous inline | lift to named class |
| spawn | `getFixedSpawnLocation` override | none (external `findSpawnLocation`) | **add** `getFixedSpawnLocation` |

---

## 2. The id round-trip (create / auto-load / reload / rename / reset)

### 2a. Persistence shape
`WorldEntry` (`src/main/java/org/xpfarm/worldcrud/WorldEntry.java`) persists the generator as a
**free-form String** field `generator` (`:36`), serialized verbatim in `toMap()` (`:107`) and read
back verbatim via `objToString` in `fromMap()` (`:127`). **Critical:** the `generator` string is
*never* passed through `WorldTypes.valueOf` — only the separate `type` field is (`parseType`,
`:135-146`). So an id like `MANDELBROT:spiral` stored in `generator` round-trips through
`worlds.yml` with **zero schema change** and never trips enum parsing. Confirms the map's
"encode-in-id, zero schema change" decision.

### 2b. The single reattach seam — `WorldGenerators.attach`
`generators/WorldGenerators.java` is the one place the persisted id string is turned back into a
live generator:
- `idFor(WorldTypes)` (`:43-53`) — maps enum → id string; returns bare `"SKYBLOCK_CLASSIC"`/`"FLAT"`/
  `"SKYBLOCK_ISLAND"`, `null` for `NORMAL`. **Takes only the enum — no param slot.**
- `attach(WorldCreator, String generatorId)` (`:60-81`) — `switch (generatorId)` on the **exact**
  string; unknown ids hit `default` and are a **silent no-op → vanilla NORMAL terrain** (`:77-79`).

### 2c. Every caller of attach / idFor (the touch-points)
| Path | Call site | What id it passes |
|---|---|---|
| **create** | `WorldManager.createWorld` `:134-135` | `idFor(worldType)` (bare enum, no param) |
| create → marker | `WorldManager:165` | writes `generatorId` into `WorldMarker` |
| create → registry | `WorldManager:169-171` | persists `generatorId` in `WorldEntry` |
| **auto-load** (boot) | `WorldRegistry.loadWorld` `:282-286` | `entry.getGenerator()` (full persisted string) |
| **reload / rename / load** | `WorldManager.reloadWorld` `:419-424` | passed-in generatorId (from `entry.getGenerator()`) |
| rename | `WorldManager:334,340,346` | `entry.getGenerator()` |
| load (adopt) | `WorldManager:700-702` | `entry.getGenerator()` |
| **reset** | `WorldManager.resetWorld` `:527` snapshots, but recreates via `createWorld` `:559,562` | **recomputes `idFor(worldType)` — DROPS the param** |
| reconnect adopt/correct | `WorldManager.generatorFor` `:793-795` → `idFor` | bare enum (no param) |

**The good news:** auto-load, reload, rename and load all pass `entry.getGenerator()` **verbatim**
into `attach`. So once a `MANDELBROT:spiral` id is persisted, the *reattach* paths already carry
the full param string end-to-end — they only need `attach` (§2b) to know how to parse it.

### 2d. `id == idFor(type)` risk assessment (the `:`-suffix scheme)

**Verdict: the `:`-suffix scheme is SAFE for persistence and reattach, but needs fixes at exactly
three write/parse points. Not safe as-is — needs-fix (small, well-localized).**

**Risk R1 (blocker) — `WorldGenerators.attach` exact-match switch.** `attach` (`:64`) matches the
whole id string; `MANDELBROT:spiral` falls to `default` → silent vanilla terrain (`:77-79`). A
Mandelbrot world would auto-load as flat NORMAL after every restart.
*Fix:* split the id on the first `:` before the switch, dispatch on the head, pass the tail to the
generator. e.g.
```java
int i = generatorId.indexOf(':');
String head  = i < 0 ? generatorId : generatorId.substring(0, i);
String param = i < 0 ? ""          : generatorId.substring(i + 1);
switch (head) {
    case MANDELBROT -> { creator.generator(MandelbrotChunkGenerator.forParam(param));
                         creator.generateStructures(false); }
    ...
}
```

**Risk R2 (blocker) — create path can't encode a param.** `WorldManager.createWorld` derives the id
solely from `idFor(worldType)` (`:134`), which has no param argument (`WorldGenerators.idFor`
`:43-53`); the command (`WorldCRUDCommand.handleCreateCommand:142-148`) throws the create arg at
`WorldTypes.parse`, which can't represent a param either. So `mandelbrot:spiral` can never reach the
registry.
*Fix:* (a) add `idFor(WorldTypes, String param)` that returns `MANDELBROT:<param>` (bare
`MANDELBROT` when param blank) and delegates to the existing bare `idFor` for other types; (b)
thread an optional `param` through `createWorld(name, type, param, borderSize)` and use it to build
`generatorId`; (c) have the command split the arg into `(type, param)` (see §3) and pass both.

**Risk R3 (data-loss on reset) — reset recomputes the id.** `resetWorld` snapshots
`generatorId = snapshot.getGenerator()` (`:527`) but then recreates via
`createWorld(name, worldType, ...)` (`:559,562`), which internally recomputes `idFor(worldType)`
(`:134`) and **discards the param**. A `MANDELBROT:seahorse` world silently resets to bare
`MANDELBROT` (classic). This is the sharp `id==idFor(type)` assumption.
*Fix:* parse the param out of the snapshot's `generator` string and pass it into the param-aware
`createWorld` from R2 — or, cleaner, give `WorldManager` a
`createWorld(name, type, explicitGeneratorId, border)` overload so reset round-trips the *exact*
persisted id instead of recomputing it.

**Non-risks (verified safe):**
- `WorldEntry.parseType` / `fromMap` — parses only the `type` field, never `generator` (`:125-127`).
  A `MANDELBROT` enum constant is a clean value; the `:param` lives only in `generator`. ✅
- `WorldMarker` (`WorldMarker.java`) — stores `type` (enum name) and `generator` (full string) as
  separate keys (`:60-66`); `fromMap` reads `generator` verbatim (`:76-77`); `read` gates only on
  the `type` field via `WorldTypes.parse` (`:108-113`). A `MANDELBROT:spiral` generator round-trips
  through the marker unchanged. ✅
- `WorldReconciler` compares markers to entries via `Objects.equals(marker.getGenerator(),
  entry.getGenerator())` (`WorldReconciler.java:156`) — full-string equality, so the param is
  compared correctly and reconnect won't spuriously "correct" a Mandelbrot world. ✅
- `WorldInfo.getType()` uses `worldType.name()` (`WorldManager.java:1073`) — enum, not the id. ✅
- **Degradation note (acceptable):** an admin `/worldcrud reconnect <name> MANDELBROT` override
  routes through `generatorFor(type)` → bare `MANDELBROT` (`WorldManager:905-907, 929`), i.e. the
  param is lost and the world reconnects as `classic`. The marker-driven path (no explicit type)
  preserves the full id from the on-disk marker. Worth a one-line note in the impl ticket, not a
  blocker.

---

## 3. `WorldTypes.parse` consumers — is splitting the create arg on `:` safe?

`WorldTypes.parse(String)` (`src/main/java/org/xpfarm/worldcrud/WorldTypes.java:19-29`) does
`valueOf(type.toUpperCase().trim())`; `getValidTypes()` (`:31-38`) returns `values()` names.

Consumers (from a full grep of the main tree):
1. `WorldCRUDCommand.handleCreateCommand:142` — the create arg.
2. `WorldCRUDCommand.handleReconnectCommand:735` — reconnect type override.
3. `WorldMarker.fromMap:74` and `WorldMarker.read:111` — the marker `type` field.

**The split must live in the create path, NOT inside `WorldTypes.parse`.** Recommended: a dedicated
helper (e.g. `WorldTypes.parseTypeAndParam(String)` returning a `(WorldTypes, String param)` pair,
or split in `handleCreateCommand`) that does `String[] p = arg.split(":", 2)` and feeds `p[0]` to
the existing `parse`. Rationale:
- The marker `type` field never contains a `:` (type and generator are stored separately, §2d), so
  the marker consumers are unaffected either way.
- The reconnect override (consumer 2) should *not* silently accept a param it will then drop (R3-
  style); keeping the split out of shared `parse` leaves that path bare-enum-only and honest.
- **`getValidTypes()` and tab-completion are unaffected:** they enumerate `values()` names
  (`WorldCRUDCommand:1346,1350` for create/reconnect completion). Adding a `MANDELBROT` enum
  constant makes it appear automatically as a bare type; presets (`classic/spiral/…`) are *not*
  auto-completed. Optional nicety: extend the arg-3 create completion to also offer
  `mandelbrot:classic`, `mandelbrot:spiral`, `mandelbrot:seahorse`, `mandelbrot:elephant`
  (mirroring geobrot `MandelCommand.java:361-364`).
- Other existing types (`NORMAL/FLAT/SKYBLOCK_*`) contain no `:`, so `split(":",2)[0]` is identity
  for them — no regression.

**Verdict: safe**, provided the `:` split is isolated to the create path.

---

## 4. Vendor / package plan

### 4a. Compatibility (verified — zero API drift)
Both plugins compile against the **identical** toolchain, so there is **no Bukkit `ChunkGenerator`
API drift to reconcile**:
- `paper-api 26.1.2.build.74-stable`, `provided` — worldcrud `pom.xml:59-60`, geobrot `pom.xml:39-40`
- `maven.compiler.release = 25` — worldcrud `pom.xml:25`, geobrot `pom.xml:25`
- `api-version: '26.1'` — worldcrud `plugin.yml:4`, geobrot `plugin.yml:7`

The `ChunkGenerator`/`BiomeProvider`/`ChunkData` signatures geobrot's `MandelbrotGenerator` uses are
the same ones the worldcrud generators use. Copy compiles as-is.

### 4b. Classes to vendor (4 source classes)
From `geobrot/src/main/java/org/xpfarm/geobrot/`:
| geobrot class | role | vendor as | changes |
|---|---|---|---|
| `utils/FractalMath.java` | escape-time + `worldToFractal` + `seedToFractalParams` | copy | can trim unused fractal variants (`julia/burningShip/tricorn/normalizeFractalType`) — out of scope per map; keep `mandelbrotEscapeTime` `:28-51`, `worldToFractal` `:107-118`, `seedToFractalParams` `:126-143`, `getMaxIterations` `:150-152` |
| `worlds/TerrainProfile.java` | locked floor/surface/relief model | copy | **drop `fromConfig`** (`:74-81`); keep `defaultProfile()` (`:62-66`) + `surfaceYFor` (`:107-109`) + `maxSurfaceY` (`:115-117`). No config surface (map decision). |
| `worlds/GeodePalette.java` | 4-tier geode materials + sub-layering | copy | **drop `fromConfig`** (`:65-80`); expose a `defaults()` factory over the `DEFAULTS` table (`:42-47`); keep `tierFor` (`:95-105`) + `geodeMaterialAt` (`:131-142`) |
| `worlds/MandelbrotGenerator.java` | the `ChunkGenerator` | **adapt** → `MandelbrotChunkGenerator` | see §4c |

**Do NOT vendor:** `worlds/FractalWorldManager.java`, `commands/MandelCommand.java`,
`GeoBrotPlugin.java`, `config/ConfigValidator.java` — WorldCRUD owns world lifecycle + commands
(map "out of scope: standalone `/mandel`").

### 4c. `MandelbrotGenerator` → `MandelbrotChunkGenerator` adaptations
1. **Flip vanilla phases off** to match the house idiom (§1) and avoid the vanilla-stone-column leak
   the other worldcrud generators document: `shouldGenerateNoise()` false (geobrot has `true`,
   `:204-207`) and `shouldGenerateSurface()` false (geobrot `true`, `:209-212`). Geobrot places its
   own solid floor at Y135→surface and returns AIR outside that band (`columnMaterialAt:112-132`),
   so the generator is already fully self-contained; leaving vanilla noise on would leak stone below
   Y135. Caves/decorations/structures are already false (`:214-232`) — keep.
2. **Lift the anonymous `BiomeProvider`** (`:237-253`) into a named `MandelbrotBiomeProvider`
   returned from `getDefaultBiomeProvider`, mirroring `IslandBiomeProvider` (§1c).
3. **Add `getFixedSpawnLocation`** (geobrot has none on the generator; it used an external
   `findSpawnLocation` `:154-176` driven by `FractalWorldManager`). At world origin the fractal
   center is inside/near the set (high escape-time → solid surface ~Y165), so a safe default is
   `new Location(world, 0.5, profile.surfaceYFor(maxIterations)+1, 0.5)` (or reuse the
   `maxSurfaceY()+2` fallback). Keep the standalone `findSpawnLocation`/`findSafeLocationAt` helpers
   only if useful; they are not required by worldcrud's create path.
4. **Hardcode presets in-tree.** geobrot resolves `(centerX, centerY, zoom)` from
   `defaults.presets.<name>.{center-x,center-y,zoom}` in config
   (`FractalWorldManager.java:72-84`). Per the map's "no config surface" decision, vendor the four
   locked preset values as in-tree constants (from geobrot `config.yml`):
   | preset | center-x | center-y | zoom |
   |---|---|---|---|
   | classic  | -0.7     | 0.0     | 1.0 |
   | spiral   | -0.16    | 1.038   | 0.8 |
   | seahorse | -0.74529 | 0.11307 | 1.5 |
   | elephant | 0.25     | 0.0     | 1.2 |
   Add a pure resolver (e.g. `MandelbrotParams.forParam(String param)`): match a preset name
   case-insensitively → its triple; else `FractalMath.seedToFractalParams(param)`; blank/absent →
   `classic`. This is the in-tree replacement for `FractalWorldManager.resolveFractalParams`
   (`:66-85`) and the parse target for `attach`'s tail (R1).
5. Keep the default no-arg ctor for a bare `MANDELBROT` id → classic; drop the
   `GeodePalette.fromConfig(new YamlConfiguration())` wiring in geobrot's default ctor (`:58-60`) in
   favor of the new `GeodePalette.defaults()` / `TerrainProfile.defaultProfile()`.

### 4d. Proposed package layout
Nest under a `mandelbrot` sub-package to keep the vendored cluster together (map suggested
`generators/mandelbrot/`):
```
src/main/java/org/xpfarm/worldcrud/generators/mandelbrot/
    MandelbrotChunkGenerator.java   (adapted from geobrot MandelbrotGenerator)
    MandelbrotBiomeProvider.java    (lifted from the anonymous PLAINS provider)
    MandelbrotParams.java           (hardcoded presets + seed resolver; new)
    TerrainProfile.java             (vendored, config parsing removed)
    GeodePalette.java               (vendored, config parsing removed)
    FractalMath.java                (vendored; unused fractal variants trimmed)
```
`WorldGenerators` (in the parent `generators` package) gains the `MANDELBROT` constant + the split
dispatch (R1) + param-aware `idFor` (R2), importing `mandelbrot.MandelbrotChunkGenerator`.

### 4e. Test conventions to mirror
WorldCRUD keeps **pure, server-free** logic unit-tested (e.g. `IslandShapeTest`,
`WorldTypesTest`, `WorldEntryTest`, `WorldMarkerTest` under `src/test/...`). The vendored pure
pieces map cleanly: `FractalMathTest`, `TerrainProfileTest`, `GeodePaletteTest`, and a preset-
resolver test already exist in geobrot (`geobrot/src/test/.../PresetResolverTest.java`) and can be
adapted. Add a `WorldGeneratorsTest` covering the `:`-split (R1) and `idFor(type, param)` (R2), plus
a `WorldEntry`/reset round-trip test guarding R3. `Biome`/live-world behavior stays for gate-7a
runtime verify (same boundary the existing generators draw).

---

## Bottom line
- **House pattern:** extend `ChunkGenerator`, place all blocks in `generateNoise`, all
  `shouldGenerate*` **false**, biome via a **named** `BiomeProvider` from `getDefaultBiomeProvider`,
  spawn via `getFixedSpawnLocation` (model: `FlatChunkGenerator` + `IslandSkyblockGenerator` /
  `IslandBiomeProvider`).
- **`:`-scheme verdict: SAFE for persistence + reattach, but needs 3 localized fixes** — R1 split
  in `WorldGenerators.attach`, R2 param-aware create (`idFor(type,param)` + threaded `createWorld`
  arg + command split), R3 reset must round-trip the persisted id instead of recomputing
  `idFor(type)`. No `worlds.yml` schema change; marker/reconciler/`WorldEntry` parsing all safe.
- **Vendor plan:** copy `FractalMath` + `TerrainProfile` + `GeodePalette` (strip config parsing),
  adapt `MandelbrotGenerator` → `MandelbrotChunkGenerator` (flip noise/surface off, named biome
  provider, add spawn, hardcode the 4 presets), into
  `generators/mandelbrot/`. Zero Bukkit API drift — identical paper-api/Java/api-version.
