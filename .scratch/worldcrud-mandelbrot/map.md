<!-- wayfinder:map -->
# Wayfinder map: Absorb Mandelbrot into WorldCRUD

## Destination

WorldCRUD absorbs geobrot's Mandelbrot capability as a first-class **`MANDELBROT`** creative-world type — the fractal generator + presets + seed + geobrot's locked terrain model, **vendored in-tree** and specced for `/sdd`. Created via `/worldcrud create <name> mandelbrot:<preset|seed>`. geobrot the standalone plugin is **retired immediately** (re-excluded, pulled from the updater, archived). Ships as WorldCRUD **v1.5.0**.

Planning effort: done when the decisions are locked and the way is clear to hand to `/sdd`.

## Notes

**Domain:** xpfarm.org ecosystem. Router: `minecraft-plugin-ecosystem`. `worldcrud` @ **v1.4.0**, PUBLIC, AGPL-3.0, Java 25 / Paper 26.1.2 / api `'26.1'`, **autonomous** mode, currently **experimental**. Runtime baseline: the Legendary stack.

**Locked decisions (charting):**
- **Absorb + supersede:** WorldCRUD becomes the single home; **geobrot is retired immediately** — re-exclude in the toolkit handbook, remove from the `minecraft-plugin-updater` manifest, archive the geobrot repo. (This reverses geobrot's 2026-08-30 reactivation; owner accepted the brief coverage gap.)
- **Vendor in-tree:** copy `FractalMath` + `TerrainProfile` + `GeodePalette` + a new `MandelbrotChunkGenerator` (adapted from geobrot's `MandelbrotGenerator`) into worldcrud's `generators/`. AGPL both sides; no shared-library infra.
- **Params = presets + seed (geobrot parity):** `classic` / `spiral` / `seahorse` / `elephant` + a free seed string (`FractalMath.seedToFractalParams`).
- **Encode the param in the generator id:** persist `MANDELBROT:<preset|seed>` in `WorldEntry.generator` — **zero schema change**; `attach()` parses the suffix. Bare `MANDELBROT` = `classic` default.
- **Command:** `/worldcrud create <name> mandelbrot:<preset|seed> [size]`; `WorldTypes.parse` splits on `:` → `(MANDELBROT, param)`; `arg[3]` = size is unaffected.
- **Presets + tuned terrain model hardcoded in-tree** (floor **Y135**, surface `153 + round(12·E/MAX)` → in-set **Y165**, gentle ~12-block relief; stack grass→dirt(3)→geode-tier-by-escape-depth→bedrock). Matches worldcrud's self-contained generators; **no config surface**.

**Seam (re-confirmed at v1.4.0):** `WorldTypes` enum (`NORMAL/SKYBLOCK_CLASSIC/FLAT/SKYBLOCK_ISLAND`) + `WorldGenerators.idFor/attach` (parameterless `new XGenerator()`) + one `ChunkGenerator` class per type in `generators/`. `WorldEntry` persists `{type, generator-id string, …}`. Create path: `WorldCRUDCommand create <name> [type] [size]`.

**Skills:** `minecraft-plugin-ecosystem` (router), `minecraft-plugin-dev` (harness/verify), `superpowers:subagent-driven-development`. Git identity `me@carmelosantana.com`.

**Execution handoff:** `/sdd` chips MUST invoke `superpowers:subagent-driven-development` by name **plus** `minecraft-plugin-dev`. Adding `MANDELBROT` is a new dev cycle (gates 4–7a) → release **v1.5.0** (gates 8–9); worldcrud is already updater-enrolled.

## Decisions so far

<!-- one line per closed ticket -->

- [Recon WorldCRUD's generator conventions](issues/01-generator-conventions-recon.md): house idiom is a self-contained `ChunkGenerator` (all `shouldGenerate*` false, blocks in `generateNoise`, named `BiomeProvider` via `getDefaultBiomeProvider`); the `MANDELBROT:<param>` id scheme is safe (zero schema change, reattach paths already pass the full id) given 3 localized fixes — split-on-`:` in `WorldGenerators.attach`, param-aware `idFor`/`createWorld`, and reset must round-trip the persisted id not recompute `idFor(type)`; vendor `FractalMath`+`TerrainProfile`+`GeodePalette`+adapted `MandelbrotChunkGenerator` into `generators/mandelbrot/` with zero Bukkit API drift.

## Not yet specified

<!-- Vendor / adaptation spec — GRADUATED: fully specified by recon 01 (see Decisions so far + research/01-generator-conventions.md). -->

- **MANDELBROT implementation milestone** — the spec is now concrete (recon [01](issues/01-generator-conventions-recon.md)): vendor `FractalMath`+`TerrainProfile`+`GeodePalette` (strip `fromConfig`) + adapt `MandelbrotChunkGenerator` (**flip `shouldGenerate*` to false**, named `MandelbrotBiomeProvider`, `getFixedSpawnLocation`, hardcode the 4 presets) into `generators/mandelbrot/`; add the `MANDELBROT` enum case; the **3 seam fixes — R1** split-on-`:` in `WorldGenerators.attach`, **R2** param-aware `idFor`/`createWorld`/`handleCreateCommand`, **R3** `resetWorld` round-trips the persisted id; unit tests + harness runtime verify (gate 7a). Keep the `:`-split out of shared `WorldTypes.parse`. → `/sdd` chip.
- **geobrot retirement milestone (immediate)** — re-exclude in `xpfarm-plugin-toolkit` handbook, remove from `minecraft-plugin-updater` `plugins.json`, archive `carmelosantana/minecraft-geobrot`. Outward actions across three repos.
- **Release v1.5.0** — worldcrud release carrying `MANDELBROT` (gates 8–9).

## Out of scope

- **geobrot's standalone `/mandel` command** — worldcrud uses its own world commands (create/tp/list/…); the command is not ported.
- **Additional fractal types** (Julia / Burning Ship / Tricorn / Buddhabrot) — never exposed by geobrot; not in scope.
- **Raw center/zoom overrides** — presets + seed only (per grilling).
