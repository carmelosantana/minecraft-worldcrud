# Task 3 review — enum + seam R1/R2/R3 + command param + icon + version bump

Review for **spec compliance** and **code quality**. Two required verdicts. This diff touches
existing lifecycle code — the highest-risk change in the feature. Scrutinize behavior-neutrality for
the four existing world types.

## Inputs
- Requirements: `.scratch/worldcrud-mandelbrot/sdd/task-3-brief.md`
- Implementer report: `.scratch/worldcrud-mandelbrot/sdd/task-3-report.md`
- Diff: `.superpowers/sdd/review-4068962..8d0ef74.diff`

## Global constraints binding this task (check against these)
- **`WorldTypes.parse` must be UNCHANGED** — the `:` split must NOT live in `parse` (locked). It
  lives only in the create path (a dedicated helper). Confirm `parse`/`getValidTypes` bodies are
  untouched except the enum constant.
- **Behavior-neutral for NORMAL/FLAT/SKYBLOCK_CLASSIC/SKYBLOCK_ISLAND.** The critical checks:
  - the old `createWorld(name,type,border)` now delegates to the new explicit-id overload passing
    `WorldGenerators.idFor(type)` — so every existing caller produces the identical id/marker/entry;
  - `attach`'s `:`-split yields `head==generatorId, param==""` for the colon-free existing ids, so
    their switch cases still match — no regression;
  - `idFor(type, param)` returns the bare `idFor(type)` for every non-MANDELBROT type (param ignored).
- **R1** (`WorldGenerators.attach`): split on first `:`, dispatch on head, `MANDELBROT` case builds
  `MandelbrotChunkGenerator.forParam(param)` + `generateStructures(false)`.
- **R2** (`idFor(type,param)` + `createWorld` explicit-id overload + `handleCreateCommand`): a
  `mandelbrot:spiral` create arg reaches the registry as `MANDELBROT:spiral`; bare `mandelbrot` →
  `MANDELBROT` (classic).
- **R3** (`resetWorld`): the two recreate calls now pass the snapshot's FULL `generatorId`
  (`snapshot.getGenerator()`), NOT a recomputed `idFor(worldType)` — so a `MANDELBROT:seahorse` world
  survives reset. Confirm both call sites (was `:559` and `:562`) changed.
- **Reconnect explicit-type override path is UNCHANGED** (accepted degradation, comment only).
- Enum gains `MANDELBROT`; MenuService gains a valid-Material icon case; `pom.xml` is `1.5.0` and the
  shaded `plugin.yml` shows `version: '1.5.0'`; `plugin.yml` commands/permissions unchanged;
  `PluginDescriptorTest` still passes.
- Pure pieces unit-tested server-free: `WorldTypes` parse/count(5), the create-arg split, `idFor`
  overloads, the R1 split, and the R3 round-trip at the pure layer. No test should require a live
  server (no `attach`/`createWorld`/`resetWorld` unit test).

## Method
Diff vs brief line-by-line; open the actual files where context is thin. The #1 risks: (a) a
regression in the four existing types' create/reset/attach behavior — trace one existing type
(e.g. FLAT) end-to-end through the new code and confirm identical id/marker/entry; (b) `parse`
accidentally handling `:`; (c) R3 not actually round-tripping (still recomputing idFor somewhere);
(d) an invalid Material name for the icon (would fail at runtime, not compile — verify the name is
real on Paper 26.1). Check tests actually assert (non-vacuous), YAGNI (no unrequested surface), and
that only the intended files changed. You need not re-run tests; flag anything making counts
untrustworthy.

## Report back
- **Spec compliance:** ✅/❌ with specifics.
- **Task quality:** approved / changes-requested; findings Critical/Important/Minor with file:line.
- If clean, say so.
