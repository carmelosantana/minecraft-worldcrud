# Task 2 review — MandelbrotChunkGenerator + MandelbrotBiomeProvider

Review for **spec compliance** and **code quality**. Two required verdicts.

## Inputs
- Requirements: `.scratch/worldcrud-mandelbrot/sdd/task-2-brief.md`
- Implementer report: `.scratch/worldcrud-mandelbrot/sdd/task-2-report.md`
- Diff: `.superpowers/sdd/review-d034fcd..4068962.diff`
- Geobrot source adapted from (read to confirm the column model was preserved verbatim):
  `/home/carmelo/Projects/Minecraft/Plugins/geobrot/src/main/java/org/xpfarm/geobrot/worlds/MandelbrotGenerator.java`
- House-idiom models to confirm the pattern was matched:
  `src/main/java/org/xpfarm/worldcrud/generators/FlatChunkGenerator.java` (flag pattern + spawn),
  `src/main/java/org/xpfarm/worldcrud/generators/IslandSkyblockGenerator.java` +
  `IslandBiomeProvider.java` (named biome provider + spawn).

## Global constraints binding this task (check against these)
- **All `shouldGenerate*` return `false` EXCEPT `shouldGenerateMobs()` == `true`.** This is the
  load-bearing fix: geobrot returned `true` from `shouldGenerateNoise`/`shouldGenerateSurface`, which
  leaks a vanilla stone column. Both must now be `false`. A flag-lock test must assert all six.
- **Bare/no-arg generator == classic `(-0.7, 0.0, 1.0)`**, NOT geobrot's no-arg `(0.0,0.0,1.0)`.
  Confirm the no-arg ctor routes through `MandelbrotParams.forParam(null)`/classic.
- `forParam(String)` static factory builds via `MandelbrotParams.forParam` +
  `TerrainProfile.defaultProfile()` + `GeodePalette.defaults()`. No `fromConfig`/YamlConfiguration.
- Column model preserved verbatim from geobrot: `FRACTAL_WORLD_SIZE=512`, the `+256` re-centering
  (world origin == fractal center), and `columnMaterialAt` layering (AIR outside floor..surface,
  BEDROCK bottom `bedrockThickness`, GRASS at surface, DIRT surface-3..surface-1, geode band below).
- Named `MandelbrotBiomeProvider` (top-level class, `Biome.PLAINS` referenced only inside method
  bodies, never static init) returned from `getDefaultBiomeProvider`.
- `getFixedSpawnLocation` added, returning a solid-surface point at world origin, matching the
  signature the other house generators use.
- Package `org.xpfarm.worldcrud.generators.mandelbrot`; AGPL headers on new files; only the two new
  main files + tests added (no existing WorldCRUD file modified, Task 1 files unchanged).

## Context (not defects)
- This is an intentional in-tree adaptation of geobrot (separate repo, being retired). Logic
  matching geobrot is correct.
- The pure Task 1 classes are consumed as-is; do not re-review them here.

## Method
Diff vs brief line-by-line; read the actual files where the diff lacks context. Verify: the six
flags (this is the #1 thing to get right — a subtle `true` here is Critical); no-arg==classic; column
math matches geobrot; biome provider is a real named class with no static-init Biome reference; spawn
returns a surface point; tests actually assert the column stack and the flags (not vacuous). Watch
for YAGNI (unrequested public API, dead helpers copied without use). You need not re-run tests; flag
anything making the counts untrustworthy.

## Report back
- **Spec compliance:** ✅/❌ with specifics.
- **Task quality:** approved / changes-requested, findings Critical/Important/Minor, cite file:line.
- If clean, say so.
