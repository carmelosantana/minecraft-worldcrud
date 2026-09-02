# Task 1 review — vendored pure fractal/terrain/palette + preset resolver

Review the diff for **spec compliance** and **code quality**. Two required verdicts: (1) spec
compliance ✅/❌, (2) task quality approved/changes-requested.

## Inputs (read these)
- Requirements (source of truth): `.scratch/worldcrud-mandelbrot/sdd/task-1-brief.md`
- Implementer report: `.scratch/worldcrud-mandelbrot/sdd/task-1-report.md`
- Diff package: `.superpowers/sdd/review-bb1010d..d034fcd.diff`

## Global constraints binding this task (verbatim, check against these)
- New package **must** be `org.xpfarm.worldcrud.generators.mandelbrot`.
- Preset triples must be **exactly**: classic (-0.7, 0.0, 1.0); spiral (-0.16, 1.038, 0.8);
  seahorse (-0.74529, 0.11307, 1.5); elephant (0.25, 0.0, 1.2). Preset match is
  **case-insensitive**; blank/null → **classic**; any non-preset string routes through
  `FractalMath.seedToFractalParams`.
- Locked terrain model (do not retune): floor **Y135**, surface `153 + round(12·E/MAX)` (in-set
  surface ~Y165). Confirm `TerrainProfile` copies these verbatim from geobrot, not altered.
- `fromConfig` **must be dropped** from both `TerrainProfile` and `GeodePalette` (no config surface).
- Every new `.java` (main + test) must carry an AGPL-3.0-or-later license header consistent with
  this repo's newer files (e.g. `generators/IslandBiomeProvider.java`).
- Tests written with the code; pure logic covered including failure/edge paths.
- This task must **not** modify any existing WorldCRUD source file (enum/seam wiring is a later task).

## Context (not defects)
- These four classes are an **intentional in-tree vendoring** of geobrot (a separate repo being
  retired); near-identical logic to geobrot is expected and correct, not duplication to flag.
- `MandelbrotParams` is new (replaces geobrot's config-driven resolver with hardcoded presets).

## Method
Compare the diff line-by-line against the brief. Verify by reading the actual files where the diff
lacks context. Check: preset values exact; case-insensitivity real; blank/null→classic; seed path
deterministic; `fromConfig` gone; terrain constants unchanged; headers present; tests actually
assert (no vacuous tests); no unrequested extra API (YAGNI); nothing outside the mandelbrot package
touched.

You do not need to re-run the tests — the implementer's report carries the counts. Flag anything
that would make the counts untrustworthy (e.g. a test that asserts nothing).

## Report back
- **Spec compliance:** ✅ or ❌ with specifics (missing / extra / wrong-value).
- **Task quality:** approved or changes-requested, with findings labeled Critical / Important / Minor.
- If clean, say so plainly.
