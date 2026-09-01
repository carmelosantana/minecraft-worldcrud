# Recon WorldCRUD's generator conventions

Type: research
Status: resolved
Blocked by: (none)

## Question

Study WorldCRUD's existing generators (v1.4.0) so the vendored `MandelbrotChunkGenerator` matches the house pattern and the **encode-in-id** seam design is validated before implementation.

Read (all under `src/main/java/org/xpfarm/worldcrud/`):
- `generators/FlatChunkGenerator.java`, `SkyblockGenerator.java`, `ClassicSkyblockGenerator.java`, `IslandSkyblockGenerator.java`, `IslandBiomeProvider.java`, `IslandShape.java`, `WorldGenerators.java`
- `WorldTypes.java`, `WorldEntry.java`, `WorldCRUDCommand.java` (the create path), `CreativeWorldService.java`, and the `WorldManager` / `WorldRegistry` attach / auto-load / reload / reset paths.

Find:
- **The house `ChunkGenerator` pattern** each generator follows — which of `generateNoise`/`generateSurface`/`shouldGenerate*` they override, and **how the biome provider is wired** (esp. `IslandBiomeProvider` — the idiom to re-express geobrot's `PLAINS` provider in).
- **The id round-trip:** exactly how `attach(creator, id)` + `idFor` + `WorldEntry.generator` flow on create / auto-load / reload / reset, and the precise point(s) where a structured id `MANDELBROT:<param>` would be parsed. **Flag any caller that assumes `generator id == enum name`** — that is the key risk for the `:`-suffix scheme.
- **`WorldTypes.parse` consumers:** confirm splitting the create arg on `:` (type vs param) won't break other types, `getValidTypes()`, or tab-completion.
- **Vendor plan:** which geobrot classes to copy (`FractalMath`, `TerrainProfile`, `GeodePalette`) and where they sit in worldcrud (proposed package layout), plus any Bukkit `ChunkGenerator` API drift between geobrot's generator and worldcrud's.

**Answer records:** the house ChunkGenerator/biome pattern with `file:line`; the exact parse/attach touch-points for the id-encoded param; any `id==enum-name` assumption (a `:`-scheme risk) with its fix; and a concrete vendor/package plan.

Findings asset: write to `.scratch/worldcrud-mandelbrot/research/01-generator-conventions.md` and link here.

## Answer

Full findings (with `file:line` evidence): [../research/01-generator-conventions.md](../research/01-generator-conventions.md).

- **House ChunkGenerator pattern** (model: `FlatChunkGenerator` + `IslandSkyblockGenerator`/`IslandBiomeProvider`): extend `ChunkGenerator` directly, place every block in `generateNoise`, return **false** from all `shouldGenerate*` (a `true` `shouldGenerateNoise` leaks a vanilla stone column — documented at `FlatChunkGenerator.java:64-69`), wire biomes via a **named** `BiomeProvider` returned from `getDefaultBiomeProvider`, and set spawn via `getFixedSpawnLocation`.
- **Id round-trip:** `generator` is a free-form String in `WorldEntry` (`:36`), never fed to `WorldTypes.valueOf` (only the separate `type` field is), so `MANDELBROT:<param>` persists with zero schema change. Reattach paths (auto-load `WorldRegistry.loadWorld:285`, reload/rename/load `WorldManager.reloadWorld:423`) already pass `entry.getGenerator()` verbatim to `WorldGenerators.attach`.
- **`:`-scheme verdict — SAFE, but needs 3 localized fixes:** **R1** `WorldGenerators.attach:64` exact-match switch → split on `:` and dispatch on the head (else `MANDELBROT:spiral` silently becomes vanilla NORMAL on every restart); **R2** create path can't encode a param (`idFor` `:43-53` + `createWorld:134` are param-blind) → add `idFor(type,param)` + thread a `param` through `createWorld` + split the create arg in `handleCreateCommand`; **R3** `resetWorld:527,559` snapshots the id but recreates via `createWorld`→`idFor(type)`, **dropping the param** → reset must round-trip the persisted id. `WorldEntry`/`WorldMarker`/`WorldReconciler`/tab-completion/`getValidTypes` all verified safe; keep the `:`-split out of shared `WorldTypes.parse`.
- **Vendor plan:** copy `FractalMath` + `TerrainProfile` + `GeodePalette` (strip their `fromConfig` — no config surface), adapt `MandelbrotGenerator` → `MandelbrotChunkGenerator` (flip `shouldGenerateNoise`/`shouldGenerateSurface` to false, lift the anonymous PLAINS provider into a named `MandelbrotBiomeProvider`, add `getFixedSpawnLocation`, hardcode the 4 presets classic/spiral/seahorse/elephant), into `generators/mandelbrot/`. **Zero Bukkit API drift** — both plugins build against identical `paper-api 26.1.2.build.74-stable`, Java 25, api `'26.1'`.
