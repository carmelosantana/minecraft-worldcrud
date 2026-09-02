# Task 3 report — Wire MANDELBROT into WorldCRUD

## Status: DONE

## Files touched (every file, one-line why)

1. **`src/main/java/org/xpfarm/worldcrud/WorldTypes.java`**
   - Added `MANDELBROT` to the enum (after `SKYBLOCK_ISLAND`); `parse(...)`/`getValidTypes()` left
     exactly as-is (no `:`-splitting added there — `getValidTypes()` now includes `MANDELBROT`
     automatically via `values()`).
   - Added the create-arg parser: `public record CreateArg(WorldTypes type, String param)` and
     `public static Optional<CreateArg> parseCreateArg(String arg)`. This is where the `:` split
     lives — `arg.split(":", 2)`, head fed to `parse(...)`, tail (or `""`) becomes `param`.

2. **`src/main/java/org/xpfarm/worldcrud/generators/WorldGenerators.java`**
   - Added `public static final String MANDELBROT = "MANDELBROT"`.
   - `idFor(WorldTypes)`: added `case MANDELBROT -> MANDELBROT;` (bare id = classic default).
   - Added the param-aware overload `idFor(WorldTypes type, String param)` exactly per the brief's
     code shape.
   - Added a pure split helper `public record SplitId(String head, String param)` and
     `static SplitId splitId(String generatorId)` (package-private method, public record so the
     same-package test can assert on it).
   - `attach(WorldCreator, String)`: now splits `generatorId` via `splitId` and dispatches on
     `split.head()`; added `case MANDELBROT -> { creator.generator(MandelbrotChunkGenerator.forParam(split.param())); creator.generateStructures(false); }`.
     Existing ids contain no `:`, so `head == generatorId` for them — behavior-neutral.
   - Imported `org.xpfarm.worldcrud.generators.mandelbrot.MandelbrotChunkGenerator`.

3. **`src/main/java/org/xpfarm/worldcrud/WorldManager.java`**
   - `createWorld(String, WorldTypes, int)` now delegates:
     `return createWorld(worldName, worldType, WorldGenerators.idFor(worldType), borderSize);`
   - New primary overload (exact signature):
     `public boolean createWorld(String worldName, WorldTypes worldType, String generatorId, int borderSize)`
     — identical body to the old 3-arg `createWorld` except it uses the passed `generatorId`
     verbatim for `attach`, the `WorldMarker`, and the `WorldEntry`, instead of recomputing
     `WorldGenerators.idFor(worldType)` internally. The populate-skyblock branch, border handling,
     and registry write stay keyed on `worldType` as before.
   - `createWorld(String, WorldTypes)` (2-arg) untouched — still delegates to the 3-arg.
   - `resetWorld`: the two recreate calls now pass the snapshotted `generatorId` explicitly instead
     of recomputing it — `createWorld(name, worldType, generatorId, borderRadius > 0 ? borderRadius : -1)`
     (both the primary attempt and the one retry). For every type other than MANDELBROT,
     `generatorId` already equals `idFor(worldType)`, so this is behavior-neutral; for MANDELBROT it
     lets a `MANDELBROT:seahorse` world round-trip its preset/seed through reset.
   - `reconnectWorld`: added one-line comments (in both branches that resolve via
     `generatorFor(type)` under an explicit type override — the orphan branch and the
     registered/mismatch branch) documenting that an explicit `/worldcrud reconnect <name> MANDELBROT`
     override drops any preset/seed to the classic default. This is the accepted, documented
     degradation called out in the brief — **not fixed**, no logic changed. The marker-driven
     (non-explicit) reconnect path is untouched and still preserves the full id via
     `orphan.detectedGenerator()` / `mismatch.detectedGenerator()`.

4. **`src/main/java/org/xpfarm/worldcrud/WorldCRUDCommand.java`**
   - Added import `org.xpfarm.worldcrud.generators.WorldGenerators`.
   - `handleCreateCommand`: replaced `WorldTypes.parse(args[2])` with
     `WorldTypes.parseCreateArg(args[2])`, extracting `worldType` and `generatorParam` (`""` when
     `args.length == 2`, i.e. type absent). Computes
     `String generatorId = WorldGenerators.idFor(worldType, generatorParam);` and calls
     `worldManager.createWorld(worldName, worldType, generatorId, borderSize)`. Unknown-type error
     message behavior unchanged. `args[3]` (border size) parsing untouched.
   - Tab-completion (`args.length == 3`, `"create"` branch): added
     `mandelbrot:classic`, `mandelbrot:spiral`, `mandelbrot:seahorse`, `mandelbrot:elephant` to the
     completion list alongside `WorldTypes.getValidTypes()`. The `"reconnect"` branch is untouched
     (bare types only — it takes no param).

5. **`src/main/java/org/xpfarm/worldcrud/MenuService.java`**
   - Added `private static final String ICON_MANDELBROT = "AMETHYST_CLUSTER";` and
     `case MANDELBROT -> ICON_MANDELBROT;` in the exhaustive type→icon switch (it would not compile
     otherwise once `MANDELBROT` was added to the enum). `AMETHYST_CLUSTER` is a valid `Material` on
     Paper 26.1 (present since 1.17) and matches the geode terrain theme.

6. **`pom.xml`**
   - `<version>1.4.0</version>` → `<version>1.5.0</version>` (line 9). This is the only version
     change; `plugin.yml` reads the version via Maven resource filtering — confirmed below, not
     hardcoded.

## Tests added/updated

- **`src/test/java/org/xpfarm/worldcrud/WorldTypesTest.java`** (updated existing): added
  `MANDELBROT` assertions to `testParseRecognizedTypes`/`testParseIsCaseInsensitive`; bumped
  `testGetValidTypes` count 4→5 and added a `MANDELBROT` containment check; added 6 new tests for
  `parseCreateArg`: `"mandelbrot:spiral"`→(MANDELBROT,"spiral"); `"mandelbrot"`→(MANDELBROT,"");
  `"MANDELBROT:Seahorse"`→(MANDELBROT,"Seahorse") (case-insensitive head, verbatim param);
  `"flat"`→(FLAT,""); `"bogus"`→empty; `null`/`""`→empty.
- **`src/test/java/org/xpfarm/worldcrud/generators/WorldGeneratorsTest.java`** (new): `idFor(MANDELBROT)`
  == `"MANDELBROT"`; `idFor(MANDELBROT,"seahorse")` == `"MANDELBROT:seahorse"`;
  `idFor(MANDELBROT,"")`/`(MANDELBROT,null)` == `"MANDELBROT"`; `idFor(FLAT,"x")` == `"FLAT"`
  (param ignored for non-MANDELBROT); `splitId("MANDELBROT:seahorse")` → head `MANDELBROT`, param
  `seahorse`; `splitId("FLAT")` → head `FLAT`, param `""`; round-trip
  `idFor(MANDELBROT,"seahorse")` → `splitId` → back to `(MANDELBROT, "seahorse")`.
- TDD was followed: both test files were written/updated first, `mvn test-compile` was run and
  confirmed to fail with the expected "cannot find symbol" errors (missing `MANDELBROT`,
  `CreateArg`, `parseCreateArg`, `idFor(type,param)`, `SplitId`, `splitId`), then the minimal
  implementation was added and `mvn test -Dtest=WorldTypesTest,WorldGeneratorsTest` was run to
  green (18 tests, 0 failures).
- Did NOT unit-test `attach` against a live `WorldCreator`, `createWorld`, or `resetWorld` — no
  server; those paths are covered by gate-7a runtime verify (not run in this task).
- `PluginDescriptorTest` passes unchanged (7 tests, 0 failures) — no new command/permission added,
  `plugin.yml` commands/permissions untouched.

## Geyser/Floodgate/ViaVersion note

This task adds no new player-facing input surface beyond a new *value* for the existing
`/worldcrud create <name> <type>` argument. World generation itself is identity/protocol-agnostic.
The one Bedrock-relevant note: Geyser bakes the command tree at login, so Bedrock clients get no
live tab-completion — the new preset tab-completion entries (`mandelbrot:classic`,
`mandelbrot:spiral`, `mandelbrot:seahorse`, `mandelbrot:elephant`) are a Java-client-only nicety.
The `mandelbrot:<preset>` argument itself is a plain string arg and remains **fully typeable** by a
Bedrock/Geyser player with no tab-completion assistance, so no functionality is lost for them.

## Verification

`source ~/.sdkman/bin/sdkman-init.sh && mvn --batch-mode --no-transfer-progress clean verify`
→ **BUILD SUCCESS**.

Test summary (tail): `Tests run: 213, Failures: 0, Errors: 0, Skipped: 0` — up from the prior 200
baseline (+13). `WorldTypesTest`: 11 tests (5 pre-existing methods, unchanged in count, + 6 new
`parseCreateArg` tests; the `MANDELBROT` assertions added to the existing
`testParseRecognizedTypes`/`testParseIsCaseInsensitive`/`testGetValidTypes` methods don't add test
*methods*, just assertions within them). `WorldGeneratorsTest`: 7 tests (new file). 6 + 7 = 13.

Jar/shading confirmation:
```
$ unzip -p target/worldcrud-1.5.0.jar plugin.yml | grep -i version
version: '1.5.0'
api-version: '26.1'
```
Confirms `pom.xml` version 1.5.0 flows through Maven resource filtering into the shaded
`plugin.yml` (not hardcoded), and `api-version` is unchanged at `'26.1'` per the house contract.

Full tail of `mvn clean verify`:
```
[INFO] Tests run: 213, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] --- jar:3.5.0:jar (default-jar) @ worldcrud ---
[INFO] Building jar: .../target/worldcrud-1.5.0.jar
[INFO]
[INFO] --- shade:3.6.2:shade (default) @ worldcrud ---
[INFO] Replacing original artifact with shaded artifact.
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

## Concerns

- None blocking. Two accepted-degradation comments were added in `WorldManager.reconnectWorld`
  (orphan branch and registered/mismatch branch) rather than one, since both branches resolve via
  `generatorFor(type)` under an explicit-type override and both silently drop a MANDELBROT
  preset/seed to classic; this is documentation only, no logic changed, and matches the brief's
  "not in scope, do not fix" instruction.
- `attach`/`createWorld`/`resetWorld` runtime behavior for MANDELBROT (actually generating a world,
  round-tripping through reset/reload with a server) is unverified here per the brief's own
  instruction to leave that to gate-7a runtime verify — flagging so that gate is not skipped before
  release.

## Follow-up fix (post-review hardening)

`resetWorld`'s `generatorId` snapshot (line ~539) fell back to `null` when `snapshot == null`,
even though `worldType` still recovers from `worldTypeMap` in that branch — this would have
attached vanilla terrain instead of the type's generator on recreate (currently unreachable since
`resetWorld` always looks up an existing registry entry, but latent). Restored the pre-refactor
self-correcting fallback:

```java
String generatorId = snapshot != null ? snapshot.getGenerator() : WorldGenerators.idFor(worldType);
```

`mvn --batch-mode --no-transfer-progress clean verify`: Tests run: 213, Failures: 0, Errors: 0,
Skipped: 0. BUILD SUCCESS.
