# Task 3 — Wire MANDELBROT into WorldCRUD: enum + seam R1/R2/R3 + command param + icon + version bump

Wire the Task 1/2 generator into WorldCRUD's world lifecycle. This task modifies **existing** files —
work carefully and preserve current behavior for all other world types. Follow TDD for the pure,
server-free pieces.

## Non-negotiables (house contract)
- Java 25, Paper `26.1.2` build 74, group `org.xpfarm`, `api-version '26.1'`. `source ~/.sdkman/bin/sdkman-init.sh` before `mvn`.
- AGPL header on any NEW `.java` file; do not add/alter headers on files you only edit.
- Tests written WITH the code for the pure pieces.
- **Geyser/Floodgate/ViaVersion safety:** this task adds no new player-facing input surface beyond a
  new *value* for the existing `/worldcrud create <name> <type>` arg. World generation is
  identity/protocol-agnostic. The one Bedrock-relevant note: Geyser bakes the command tree at login
  and Bedrock clients get no live tab-completion, so preset tab-completion is a Java-only nicety —
  the `mandelbrot:<preset>` arg must be **typeable in full** (it is: it's a plain string arg). State
  this in your report.

## Already in the tree (Tasks 1–2, do not modify)
- `org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGenerator`
  - `public static MandelbrotChunkGenerator forParam(String param)` — preset|seed|blank→classic.
  - no-arg ctor == classic.
- `MandelbrotParams.forParam(String)`, `FractalMath`, `TerrainProfile`, `GeodePalette` — all present.

## The changes

### Enum — `src/main/java/org/xpfarm/worldcrud/WorldTypes.java`
Add `MANDELBROT` to the enum (after `SKYBLOCK_ISLAND`). Leave `parse(...)` and `getValidTypes()`
**exactly as-is** — do NOT add any `:`-splitting to `WorldTypes.parse` (locked decision: the `:`
split lives only in the create path). `getValidTypes()` will now include `MANDELBROT` automatically.

Add a pure create-arg parser (this is where the `:` split lives). Recommended: a small static helper
returning `(WorldTypes type, String param)`. Put it wherever it is cleanly unit-testable — either a
static method on `WorldTypes` (e.g. `parseCreateArg(String)`) returning a small record, or in
`WorldGenerators`. Behavior:
- `split(":", 2)` on the arg; feed `head` to `WorldTypes.parse`; `param` = tail or `""`.
- `"mandelbrot:spiral"` → `(MANDELBROT, "spiral")`; `"mandelbrot"` → `(MANDELBROT, "")`;
  `"flat"` → `(FLAT, "")`; `"bogus"` → empty/absent type. Case-insensitive on the type head (via the
  existing `parse`). Other existing types contain no `:`, so this is identity for them.

### Generator registry — `src/main/java/org/xpfarm/worldcrud/generators/WorldGenerators.java`
1. Add constant `public static final String MANDELBROT = "MANDELBROT";`.
2. `idFor(WorldTypes)` (currently `:43-53`, exhaustive switch, no default) — add
   `case MANDELBROT -> MANDELBROT;` (bare id = classic default).
3. **R2** — add param-aware overload:
   ```java
   public static String idFor(WorldTypes type, String param) {
       if (type == WorldTypes.MANDELBROT && param != null && !param.isBlank()) {
           return MANDELBROT + ":" + param.trim();
       }
       return idFor(type); // bare MANDELBROT (classic) or unchanged for other types
   }
   ```
4. **R1** — make `attach` (currently `:60-81`) split the id on the first `:` and dispatch on the head:
   ```java
   int i = generatorId.indexOf(':');
   String head  = i < 0 ? generatorId : generatorId.substring(0, i);
   String param = i < 0 ? ""          : generatorId.substring(i + 1);
   switch (head) {
       case SKYBLOCK_CLASSIC -> { ... }   // unchanged
       case FLAT -> { ... }               // unchanged
       case SKYBLOCK_ISLAND -> { ... }    // unchanged
       case MANDELBROT -> {
           creator.generator(MandelbrotChunkGenerator.forParam(param));
           creator.generateStructures(false);
       }
       default -> { /* unknown id: vanilla */ }
   }
   ```
   The existing ids contain no `:`, so `head == generatorId` for them — no regression. Import
   `org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGenerator`.
5. To keep the split testable without a live `WorldCreator`, consider extracting the split into a
   pure helper (e.g. a package-private `static String[] splitId(String)` or a small record) that both
   `attach` and your R1 unit test call. Your call — but the R1 split must have a server-free unit test.

### Create path threading — `src/main/java/org/xpfarm/worldcrud/WorldManager.java`
**R2** — make `createWorld` param/id-aware without breaking existing callers:
- Introduce a primary overload that takes the **explicit generator id verbatim** (do NOT recompute
  `idFor(worldType)` inside it):
  `public boolean createWorld(String worldName, WorldTypes worldType, String generatorId, int borderSize)`
  — identical to the current `createWorld(name, type, border)` body (`:104-181`) EXCEPT it uses the
  passed `generatorId` directly for `attach`, the `WorldMarker`, and the `WorldEntry` (instead of
  `WorldGenerators.idFor(worldType)` at `:134`). Everything else (populate branch keyed on
  `worldType`, border, registry) stays keyed on `worldType` as today.
- Change the existing `createWorld(name, type, borderSize)` (`:104`) to **delegate**:
  `return createWorld(worldName, worldType, WorldGenerators.idFor(worldType), borderSize);`
  so every current caller keeps identical behavior.
- `createWorld(name, type)` (`:100`) stays as-is (delegates to the 3-arg).

**R3** — `resetWorld` (`:495`) already snapshots the FULL persisted id:
`String generatorId = snapshot != null ? snapshot.getGenerator() : null;` (`:527`). Change the two
recreate calls (`:559` and `:562`) from
`createWorld(name, worldType, borderRadius > 0 ? borderRadius : -1)`
to the explicit-id overload
`createWorld(name, worldType, generatorId, borderRadius > 0 ? borderRadius : -1)`
so a `MANDELBROT:seahorse` world round-trips its preset/seed through reset instead of dropping to
classic. (For all other types `generatorId` already equals `idFor(type)`, so this is behavior-neutral
for them.)

**Do NOT change** the reconnect path (`generatorFor`/`:900-945`). The marker-driven reconnect already
preserves the full id via `orphan.detectedGenerator()`/`mismatch.detectedGenerator()` (WorldMarker
round-trips `MANDELBROT:<param>`); only the *explicit* `/worldcrud reconnect <name> MANDELBROT`
override drops the param to classic — an accepted, documented degradation, **not** in scope. Add a
one-line code comment noting it; do not "fix" it.

### Command — `src/main/java/org/xpfarm/worldcrud/WorldCRUDCommand.java`
`handleCreateCommand` (`:122-170`): currently `WorldTypes.parse(args[2])` (`:142`) then
`worldManager.createWorld(worldName, worldType, borderSize)` (`:165`). Change to:
- parse `args[2]` via the new create-arg parser into `(type, param)`;
- on unknown type, keep the existing error message behavior (`:144-145`);
- compute `String generatorId = WorldGenerators.idFor(type, param);`
- call `worldManager.createWorld(worldName, type, generatorId, borderSize)`.
Bare `mandelbrot` → param `""` → classic. `mandelbrot:spiral` → `MANDELBROT:spiral`. `args[3]` (size)
is unaffected.

Tab-completion (`:1345-1352`, the `args.length == 3` "create" branch): **also** offer the four preset
forms alongside the bare type names — add `mandelbrot:classic`, `mandelbrot:spiral`,
`mandelbrot:seahorse`, `mandelbrot:elephant` to the create completion list (mirrors geobrot). Leave
the "reconnect" branch bare-types-only (it does not accept a param). Minor nicety — keep it simple.

### Menu icon — `src/main/java/org/xpfarm/worldcrud/MenuService.java`
The type→icon switch (`:178-182`) is exhaustive (no default) so it will not compile until you add a
`MANDELBROT` case. Add an icon constant (suggest `AMETHYST_CLUSTER` — matches the geode terrain) and
`case MANDELBROT -> ICON_MANDELBROT;`. Verify the Material name is valid on Paper 26.1.

### Version — `pom.xml`
Bump `<version>1.4.0</version>` (`:9`) → `<version>1.5.0</version>`. This is the only version change;
`plugin.yml` reads the version from Maven filtering (confirm — do not hardcode).

## Tests (TDD, server-free)
- **`WorldTypesTest`** (existing — update): `parse("MANDELBROT")`/`"mandelbrot"` → `MANDELBROT`;
  `getValidTypes()` now length **5** and contains `MANDELBROT`. Update any count assertion from 4→5.
- **create-arg parser test** (new or in `WorldTypesTest`): `"mandelbrot:spiral"`→(MANDELBROT,"spiral");
  `"mandelbrot"`→(MANDELBROT,""); `"MANDELBROT:Seahorse"`→(MANDELBROT,"Seahorse") (type case-insensitive,
  param preserved verbatim); `"flat"`→(FLAT,""); `"bogus"`→empty.
- **`WorldGeneratorsTest`** (new): `idFor(MANDELBROT)` == `"MANDELBROT"`; `idFor(MANDELBROT,"seahorse")`
  == `"MANDELBROT:seahorse"`; `idFor(MANDELBROT,"")`/`(MANDELBROT,null)` == `"MANDELBROT"`;
  `idFor(FLAT,"x")` == `"FLAT"` (param ignored for non-mandelbrot); the **R1 split** (via your pure
  helper): `"MANDELBROT:seahorse"` → head `MANDELBROT`, param `seahorse`; `"FLAT"` → head `FLAT`,
  param `""`; and the **R3 round-trip** at the pure layer: `idFor(MANDELBROT,"seahorse")` then split
  yields back `(MANDELBROT, "seahorse")`.
- Do NOT unit-test `attach` against a live `WorldCreator`, `createWorld`, or `resetWorld` (need a
  running server) — those are covered by gate-7a runtime verify. Test the pure split/`idFor`/parse.
- Confirm `PluginDescriptorTest` still passes unchanged (no new command/permission is added — `create`
  is existing; do not touch `plugin.yml` commands/permissions).

## Verify before reporting
`mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS** (not just `test` — run the
full `verify` so shading is exercised), all tests green (prior 200 + your new ones). Report the tail
and the new total.

## Report (full detail to `.scratch/worldcrud-mandelbrot/sdd/task-3-report.md`; return status + commits + 1-line test summary + concerns)
Include: every file touched with a one-line why, the exact new `createWorld` overload signature, the
create-arg parser location/signature, the chosen menu icon Material, confirmation `pom.xml` is 1.5.0
and the shaded `plugin.yml` shows `version: '1.5.0'`, the Geyser/Floodgate note, and the `mvn verify`
tail with the test total.
