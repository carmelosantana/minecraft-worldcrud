# New or Edited Plugin Checklist

Leave an unchecked box with a short explanation when a gate is not complete; do not silently remove inapplicable checks.

- Plugin name: `WorldCRUD`
- Slug: `worldcrud`
- Repository: `worldcrud` (local; remote not verified during this change)
- Owner: `Carmelo Santana`
- Target version: `1.3.0` (minor — Milestone 2 reconnect/forget **and** Milestone 4 creative world + native world-jump menu, integrated together; builds on M1's `1.2.0`)
- Paper version: `26.1.2 build 74`
- Java version: `25`
- Updater destination: `worldcrud.jar` (not verified against the manifest during this change)
- External services: `none`
- Status: `experimental` (reclassified from `active` on 2026-09-01 — player-owned-skyblock is a new beta feature under live testing. Released **normally like every other plugin** per owner direction: v1.4.0 is a non-prerelease GitHub release, updater entry plain + unpinned. `experimental` is a maturity label only, not a release mechanism. Promote back to `active` once live skyblock spawn + gameplay is confirmed on play.xpfarm.org)
- Autonomy: `autonomous`

Maven `artifactId`: `worldcrud`. `plugin.yml` name: `WorldCRUD`. Releasable JAR: `worldcrud-<version>.jar`.

The `1.1.2` sections below are the prior patch's record and are left intact as history. The `1.2.0`
Milestone 1 and the `1.3.0` Milestone 2 and Milestone 4 evidence are recorded immediately below
(newest first); the combined-integration evidence for the shipped `1.3.0` is at the top.

---

## 1.5.0 — MANDELBROT creative world type (absorb geobrot) (2026-09-01)

- Target version: `1.5.0 (minor)` — new feature: a fifth world type `MANDELBROT` and its fractal
  generator, absorbed from the (now-retiring) geobrot plugin and **vendored in-tree**, on top of the
  shipped `1.4.0`. Canonical type set is now
  `NORMAL` / `SKYBLOCK_CLASSIC` / `FLAT` / `SKYBLOCK_ISLAND` / `MANDELBROT`.
- Scope: **generator + seam only.** Vendored geobrot's pure pieces (`FractalMath`, `TerrainProfile`,
  `GeodePalette`, config parsing stripped) plus a new `MandelbrotParams` preset/seed resolver, and
  adapted geobrot's `MandelbrotGenerator` → `MandelbrotChunkGenerator` + named
  `MandelbrotBiomeProvider`, all under `generators/mandelbrot/`. Params = 4 presets
  (`classic`/`spiral`/`seahorse`/`elephant`) + a free seed string
  (`FractalMath.seedToFractalParams`), encoded in the persisted generator id as
  `MANDELBROT:<preset|seed>` (bare `MANDELBROT` = `classic`) — **zero worlds.yml schema change**.
  Created via the existing admin path `/worldcrud create <name> mandelbrot[:<preset|seed>] [size]`.
  geobrot the standalone plugin is **not** retired here (separate chip); no `/mandel` command ported.
- Locked terrain model (config-free, hardcoded per codebase convention): floor **Y135** (2 bedrock),
  surface `153 + round(12·E/MAX)` (in-set surface **Y165**), gentle ~12-block relief; column stack
  grass → dirt(3) → geode-tier-by-escape-depth (calcite/amethyst/prismarine/copper/…) → bedrock;
  AIR (void) below the floor and above the surface (no vanilla noise). Fractal framed across a fixed
  512-block window **centered on world origin**. Spawn = origin surface + 1 via `getFixedSpawnLocation`.
- 3 seam fixes (recon-driven): **R1** `WorldGenerators.attach` splits the id on `:` and dispatches on
  the head, building `MandelbrotChunkGenerator.forParam(param)`; **R2** param-aware create
  (`idFor(type,param)` + a param/id-aware `WorldManager.createWorld` overload + `handleCreateCommand`
  parses `mandelbrot:<preset|seed>`); **R3** `resetWorld` round-trips the **persisted** id (not a
  recomputed `idFor(type)`) so a preset/seed survives reset. The `:`-split is kept **out** of shared
  `WorldTypes.parse`. Menu icon `AMETHYST_CLUSTER`. `pom.xml` `1.4.0`→`1.5.0`.
- Autonomy: `autonomous` (carried from the header above).
- Branch: `claude/eager-jennings-6a9954` (off local `main` @ `v1.4.0`/`bb1010d`). Executed with
  `superpowers:subagent-driven-development` (3 tasks — vendor pure classes, adapt generator, wire the
  seam — each with an independent spec+quality review; a whole-branch review on Opus returned no
  Critical/Important; one Minor hardening applied). Commits `d034fcd`, `4068962`, `8d0ef74`,
  `f509699`. **Not tagged/released here — v1.5.0 release (gates 8–9) is a separate follow-up chip.**

### Gate 4 — Compatibility
- [x] Compiled Java 25 against Paper `26.1.2` build 74; embedded `plugin.yml` `api-version: '26.1'`
      (verified in shaded JAR). **No new dependencies** — the vendored generator uses only stable
      Bukkit API (`ChunkGenerator`, `BiomeProvider`, `ChunkData`, `Material`, `Biome`, `Location`);
      identical toolchain to geobrot so **zero API drift**. `softdepend: [floodgate]` unchanged;
      no `depend`/`loadbefore` needed (generator links no external plugin).
- [x] Geyser/Floodgate/ViaVersion safety: **no new player-facing input surface** — only a new *value*
      for the existing `/worldcrud create <name> <type>` arg. World generation is identity- and
      protocol-agnostic (identical for Java, Floodgate-linked, and ViaVersion-bridged clients).
      Bedrock note: Geyser bakes the command tree at login and gives Bedrock clients no live
      tab-completion, so the added `mandelbrot:<preset>` tab-completions are a Java-only nicety — the
      arg is a plain string, hand-typeable in full by any client. No chat prompts, forms, inventory
      UI, or protocol assumptions.
- [x] Root-cause guard against the "vanilla noise leaked stone under the generator" bug carried over
      from geobrot: geobrot returned `true` from `shouldGenerateNoise()`/`shouldGenerateSurface()`;
      the vendored `MandelbrotChunkGenerator` returns **false** from all six `shouldGenerate*` except
      `shouldGenerateMobs()` (true), placing every block explicitly. A flag-lock unit test asserts all
      six so the regression cannot silently return; verified live at gate 7a (no stone below Y135).

### Gate 5 — External services
- [x] N/A — no network/endpoint/integration code. Pure block placement + a pure single-biome
      provider; no outbound calls, no config surface (presets/values hardcoded in-tree).

### Gate 6 — Tests and build
- [x] `mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS**,
      `Tests run: 213, Failures: 0, Errors: 0, Skipped: 0` (was 158; **+55** new across the three
      tasks: FractalMath/TerrainProfile/GeodePalette/MandelbrotParams pure tests, the
      MandelbrotChunkGenerator column-stack + flag-lock tests over a fake `ChunkData`, the
      MandelbrotBiomeProvider class-load test, and the `WorldTypes`/`WorldGenerators` seam tests
      covering the `:`-split (R1), `idFor(type,param)` (R2), and the id round-trip (R3) — all
      server-free). `PluginDescriptorTest` unchanged and green (no new command/permission).
- [x] Shaded JAR inspected: `target/worldcrud-1.5.0.jar`; embedded `plugin.yml` shows
      `version: '1.5.0'`, `main: org.xpfarm.worldcrud.WorldCRUDPlugin`, `api-version: '26.1'`,
      `softdepend: [floodgate]`, and **commands/permissions unchanged**. All 7 `generators/mandelbrot`
      classes are shaded in; **no `org/bukkit` or `io/papermc` server API bundled** (comes from the
      runtime classpath); no secret-bearing file leaked into the JAR.

### Gate 7a — single-plugin runtime verification
- [x] Disposable Legendary stack (`scripts/test-stack.sh up` → `rcon` → `down`), JAR
      `worldcrud-1.5.0.jar`. Paper `Done (22.6s)`; Java port served a real Minecraft handshake
      (Paper 26.1.2, protocol 775). `rcon "plugins"` → all four **green**: `floodgate`,
      `Geyser-Spigot`, `ViaVersion`, `WorldCRUD` — cross-play stack started together. Zero WorldCRUD
      SEVERE/stacktrace stack-wide; no leaked secrets.
- [x] **Create + param persistence (R2).** `worldcrud create m1 mandelbrot`,
      `create m2 mandelbrot:spiral`, `create m3 mandelbrot:seed=hello` all → success. `worlds.yml`
      persisted `generator: MANDELBROT` / `MANDELBROT:spiral` / `MANDELBROT:seed=hello` respectively
      (zero schema change). Pre-existing `creative` → `generator: FLAT` and NORMAL worlds → `null`
      **intact** — the seam is behavior-neutral for the four existing types.
- [x] **HARD CONSTRAINT verified on the REAL generated worlds** (forceloaded chunks,
      `execute in minecraft:<world> run execute if block`). **m1 (classic, origin in-set)** column at
      (0,·,0): **air@166**, **grass_block@165** (surface; matches `info` spawn 166 = surface+1),
      **dirt@162–164**, **amethyst_block@150** (geode band present), **bedrock@135–136** (floor),
      **air@120/134** (void below floor). **m2 (spiral)** surface **grass@159** (spawn 160), bedrock@135,
      air@130; **m3 (seed=hello)** surface **grass@154** (spawn 155), bedrock@135, air@120 — three
      genuinely distinct centered fractals (distinct origin surface heights 165/159/154 from distinct
      preset/seed centers). **Negative probes:** `stone` at (0,100,0)/(0,50,0) in m1, (0,100,0) in m2,
      (0,80,0) in m3 all **Test failed** → **no vanilla stone leak anywhere below the floor** (the
      `shouldGenerateNoise=false` fix holds at runtime).
- [x] **Reset preserves the preset (R3).** `worldcrud reset m2` → `worlds.yml` still
      `generator: MANDELBROT:spiral`; `info m2` spawn stayed **160** (spiral surface 159) and re-probe
      confirmed **grass@159 = passed, grass@165 (classic height) = failed** — the world came back as
      spiral, not silently reset to classic. Stack torn down, slot lease released
      (`stack down, slot released`).
- [ ] 7b full-roster integration matrix — **out-of-band, not required for release**
      (`minecraft-plugin-matrix`, triggered by a manifest/version bump). Not run for this change.

**Behaviors this gate could NOT reach (carried to gate 12 play-test):**
- **No client join performed** (headless, by design). The generated *shape* IS inspectable and was
  verified block-by-block via RCON `execute if block` above, but what a **Java or Bedrock client
  renders** — how the fractal dome, the amethyst/geode underside, and the PLAINS biome tint actually
  look in-world, and whether the fractal reads as visually coherent/centered on approach — was not
  observed. Needs a real client on `play.xpfarm.org`.
- **Fall-into-void behavior** for a player who walks off the fractal edge (void below Y135) is the
  same creative-world concern addressed for FLAT/skyblock in 1.3.1; not re-exercised here (no client
  join). Spawn is on solid surface, so spawn-in-void is not a risk.
- **Menu icon render** (`AMETHYST_CLUSTER` for the MANDELBROT entry in the native world-jump menu)
  not visually confirmed — needs a client opening the menu.

### Gate 8 — CI/CD
- [x] Successful **main** Actions run recorded before tagging: run `33580776038` ("Build and release")
      on `0507e96` (origin/main) → **completed / success**. Branch `claude/eager-jennings-6a9954`
      fast-forwarded onto `main` (`bb1010d..0507e96`), pushed to origin.

### Gate 9 — Release
- [x] Semantic version `1.5.0` matches `pom.xml` `<version>`, the filtered `plugin.yml`
      (`version: '1.5.0'` in the shaded JAR), and the tag `v1.5.0`.
- [x] Annotated tag `v1.5.0` created on the green commit `0507e96` and pushed; the `v*` release
      workflow run `33580864463` → **completed / success**.
- [x] GitHub release `v1.5.0` published — **non-draft, non-prerelease**; assets = exactly one
      updater-matching JAR (`worldcrud-1.5.0.jar`) + `SHA256SUMS.txt`, **no `original-*` intermediate**.
- [x] `sha256sum --check SHA256SUMS.txt` → `worldcrud-1.5.0.jar: OK` (downloaded from the release).

**Next step:** `minecraft-plugin-updater` (gate 10) — worldcrud is already enrolled (plain, unpinned),
so the manifest dry-run should resolve `v1.5.0` with no edit. `minecraft-plugin-matrix` (7b) remains
**out-of-band** and was not a prerequisite for this release. Client-render / live-join behaviors from
gate 7a stay a gate-12 play-test obligation (owner will test on `play.xpfarm.org`).

---

## 1.4.0 — player-owned skyblock Chip 0: `SKYBLOCK_ISLAND` generator (2026-08-30)

- Target version: `1.4.0 (minor)` — new feature: a fourth world type `SKYBLOCK_ISLAND` and its
  generator, on top of the shipped `1.3.2`. Canonical type set is now
  `NORMAL` / `SKYBLOCK_CLASSIC` / `FLAT` / `SKYBLOCK_ISLAND`.
- Scope: **generator-only** (Chip 0 of the player-owned-skyblock plan). New survival aquatic-lagoon
  skyblock — **twin islets** sharing one sealed lagoon, reached by water travel. `SKYBLOCK_CLASSIC`
  and `ClassicSkyblockGenerator` are **left completely intact**. Ownership, the `/island` command,
  and invites are later chips (A/B) and are **not** in this change. New classes (all under
  `generators/`): `IslandShape` (pure classifier + Y/footprint constants), `IslandSkyblockGenerator`
  (extends `ChunkGenerator` directly), `IslandBiomeProvider`. Wired via `WorldTypes`,
  `WorldGenerators.idFor/attach`, `WorldManager` create-scheduling + `populateSkyblockWorld`,
  `MenuService` icon (`TURTLE_EGG`). Testable via the existing admin path:
  `/worldcrud create <name> SKYBLOCK_ISLAND`.
- Build-time balance decisions recorded (config-free, per codebase convention): primary islet
  center (0,0) r=4, secondary center (16,0) r=3 (~9 water blocks apart); lagoon = a "capsule" around
  the segment (0,0)-(16,0); open water radius 7, retaining **WALL** ring 7<d≤8; lagoon depth 4
  (water Y97-100, single **sand** floor Y96, void Y95↓); islets dirt Y98-100 + grass Y101; beaches
  and walls full-height sand Y96-100 (seal + turtle habitat); world spawn (0,102,0) on the primary
  islet; starter chest (7 stacks): lava bucket, 2 ice, 3 oak saplings, 5 bone meal, 5 bread,
  1 turtle egg, 2 wheat seeds; biomes WARM_OCEAN over water / BEACH over land+beach+wall / PLAINS
  over void (drives fish, drowned, turtle spawns).
- Autonomy: `autonomous` (carried from the header above).
- Branch: `claude/quirky-chandrasekhar-66ffa5` (off local `main` @ `v1.3.2`). Executed with
  `superpowers:subagent-driven-development` (2 tasks + a runtime-triggered fix wave, each with an
  independent spec+quality review; broad whole-branch review on Opus). Commits `720b453..8e613e5`.

### Gate 4 — Compatibility
- [x] Compiled Java 25 against Paper `26.1.2` build 74; embedded `plugin.yml` `api-version: '26.1'`
      (verified in shaded JAR). No new dependencies; `softdepend: [floodgate]` unchanged. The
      generator uses only stable Bukkit API (`ChunkGenerator`, `BiomeProvider`, `ChunkData`).
- [x] Geyser/Floodgate/ViaVersion safety: generator-only change with **no player-facing input
      surface** — no chat, forms, inventory UI, or protocol assumptions. World generation is
      identity- and protocol-agnostic, identical for Java, Floodgate-linked, and ViaVersion-bridged
      Bedrock clients. `MenuService` gains only one icon entry (`TURTLE_EGG`) for the new type.
- [x] Root-cause guard for the prior "vanilla noise leaked stone under the generator" bug:
      `IslandSkyblockGenerator extends ChunkGenerator` directly (NOT the base `SkyblockGenerator`
      which returns `shouldGenerateNoise()==true`) and returns `shouldGenerateNoise()==false`,
      placing every block explicitly — mirroring `FlatChunkGenerator`. A unit test now locks all six
      `shouldGenerate*` flags false so the regression cannot silently return.

### Gate 5 — External services
- [x] N/A — no network/endpoint/integration code. The generator is pure block placement + a pure
      biome provider; no outbound calls.

### Gate 6 — Tests and build
- [x] `mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS**,
      `Tests run: 158, Failures: 0, Errors: 0, Skipped: 0` (was 153; +5 net from the new
      `IslandShapeTest` and `IslandSkyblockGeneratorTest`). The hard-constraint tests assert over the
      generator's block output via a hand-rolled fake `ChunkData`: **every open-water column = exactly
      one SAND at Y96, WATER 97-100, AIR (void) at Y95**; islets are dirt-over-void; **no
      STONE/COBBLESTONE/DEEPSLATE/BEDROCK anywhere**; twin islets separated by water; a
      neighbor-scan proves **no water column borders void** (lagoon sealed). `WorldTypesTest` updated
      (parse + count 4).
- [x] Shaded JAR inspected: `target/worldcrud-1.4.0.jar`; embedded `plugin.yml` shows
      `version: '1.4.0'`, `main: org.xpfarm.worldcrud.WorldCRUDPlugin`, `api-version: '26.1'`,
      `softdepend: [floodgate]`. All `Island*`/`WorldGenerators` classes present, `ClassicSkyblock`
      intact; no `original-*` shipped; no server API (Paper/Bukkit) or secret-bearing file bundled;
      descriptor parses as valid YAML.

### Gate 7a — single-plugin runtime verification
- [x] Disposable Legendary stack (`scripts/test-stack.sh up` → `rcon` → `down`), JAR
      `worldcrud-1.4.0.jar` (fixed build). Paper `Done (15.6s)`; Java port served a real Minecraft
      handshake (Paper 26.1.2, protocol 775). `rcon "plugins"` → all four **green**: `floodgate`,
      `Geyser-Spigot`, `ViaVersion`, `WorldCRUD` — cross-play stack started together. Zero WorldCRUD
      SEVERE/stacktrace stack-wide; no leaked secrets.
- [x] `worldcrud create islandtest SKYBLOCK_ISLAND` → success; `worldcrud info islandtest` → **Type:
      SKYBLOCK_ISLAND, Spawn: 0.0, 102.0, 0.0** (spawn set on the primary islet as designed).
- [x] **HARD CONSTRAINT verified on the REAL generated world** (forceloaded chunks, `execute if
      block`): open water (8,0) → water@100, **sand@96**, **air@95** (void below the single sand →
      breaking it drains the lagoon into the void); primary islet (0,0) → grass@101, dirt@98-100,
      **air@97** (dirt over void); secondary islet (16,0) → grass@101, air@97 (**twin islets**
      present with open water between). Negative probes: `stone` at (0,96,0)/(8,95,0)/(0,99,0) all
      **Test failed** → **no stone anywhere** to dig down to.
- [x] **Lagoon sealed** (the fix for perimeter waterfalls into the void): WALL ring at capsule-dist
      7<d≤8 places sand Y96-100 — (8,8)→sand@100 & sand@96, (8,9)→void; both flanks and both end
      caps ((24,0) wall / (25,0) void, water at (23,0)/(-7,0)) confirmed. Full-height beaches: (5,0)
      → sand@96 and sand@100. Review independently proved the seal watertight (distance function is
      1-Lipschitz; WALL band provably ≥1 block thick on every orthogonal ray).
- [x] **Starter chest filled** (fix: write to the live block entity via `getBlockInventory()` — the
      snapshot `getInventory()+update()` pattern was empty at runtime): `data get block -2 102 0
      Items` and per-item `execute if data` confirm all 7 present — lava_bucket, ice, oak_sapling,
      bone_meal, bread, turtle_egg, wheat_seeds.
- [x] Biomes drive aquatic spawns: `if biome` → water column = **warm_ocean**, beach sand (5,0) =
      **beach** (turtle nesting). Stack torn down, slot lease released (`stack down, slot released`).
- [ ] 7b full-roster integration matrix — **out-of-band, not required for release** (`minecraft-plugin-matrix`,
      triggered by a manifest/version bump). Not run for this change.

**Behaviors this gate could NOT reach (carried to gate 12 play-test):**
- **No client join performed** (headless, by design). The generated *shape* IS inspectable and was
  verified via RCON/`execute if block` above, but what a **Java or Bedrock client renders** — how the
  lagoon, beaches, and biome tints actually look in-world, and whether the aquatic mobs (turtles,
  fish, drowned) actually *spawn* over time — was not observed. Needs a real client on
  `play.xpfarm.org`.
- **Known cosmetic limitation:** biomes are stored at 4×4×4 cell resolution, so the small islet
  interior can sample an adjacent ocean biome (the islet center probed `warm_ocean` rather than
  `beach`). Harmless — the islet top is grass (turtles don't nest there); the turtle-nesting **sand
  beaches read `beach` correctly** and water reads `warm_ocean`, so aquatic spawning intent holds.
- **Event/item firing** (e.g. whether a placed turtle egg hatches) awaits the RCON test-harness
  plugin; `rcon` proves the world/blocks, not downstream event behavior.
- **⚠️ Spawn-on-client is the top gate-12 watch item.** A live server test (pre-v1.4.0, old generator)
  had a player "start inside something, no items, couldn't see" — i.e. spawned embedded in blocks.
  v1.4.0 sets spawn `0,102,0` and the shape is RCON-verified, but no client actually joined, so
  real-client spawn safety is unproven. Confirm on the first live join that the player spawns in open
  air on the primary islet, not inside/under terrain.

### Gate 8 — CI/CD
- [x] Main-branch Actions run `33507182121` = **completed / success** on `bcb872c` — recorded before
      tagging (gate: never tag a red/in-flight commit).

### Gate 9 — Release `v1.4.0`
- [x] Version `1.4.0` matches `pom.xml`, embedded `plugin.yml` (`version: '1.4.0'`), and the tag.
- [x] Annotated tag `v1.4.0` on verified commit `bcb872c`; tag Actions run `33507329884` =
      **completed / success**.
- [x] Release published: `v1.4.0`, draft=false, **prerelease=false** (marked `--latest`). Assets:
      exactly `worldcrud-1.4.0.jar` + `SHA256SUMS.txt`; no `original-*`.
- [x] Downloaded assets pass `sha256sum --check` → `worldcrud-1.4.0.jar: OK`.
- [x] `CURRENT_STATE.md` § Active Plugin Releases release cell set to `v1.4.0` in the working tree
      (local handbook; **left uncommitted** per the recorded concurrency gotcha — other sessions carry
      uncommitted rows there).
- Release URL: https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.4.0
- **Release-mechanics note (owner direction 2026-09-01):** shipped as a **normal release like every
  other plugin** — no beta channel. (v1.4.0 was briefly flagged prerelease during enrollment, then the
  owner directed "release them both like normal, don't pin, just get them online"; the release was
  reverted to non-prerelease and the manifest entry left plain/unpinned. `experimental` remains only a
  maturity **classification**, not a release/updater mechanism.)

### Gate 10 — Updater
- [x] `WorldCRUD` manifest entry in `carmelosantana/minecraft-plugin-updater` is a plain, **unpinned**
      entry (repo, `worldcrud.jar` destination, anchored `^worldcrud-[0-9].*\.jar$` regex, legacy
      globs) — identical shape to every other active plugin; no `pin`/`allow_prerelease`.
- [x] `python3 -m json.tool` valid; `python3 -m unittest discover -s tests` → 11 passed (covers
      install/no-op/backup/legacy-archival/checksum logic).
- [x] Disposable-dir dry-run resolves the normal `/latest`: `WorldCRUD: would install v1.4.0`
      (before normalization it wrongly resolved v1.3.2 — proof the plain-entry fix works).
- [x] Manifest committed + pushed: `carmelosantana/minecraft-plugin-updater@36c6c33`.
- Note: full sandbox no-op/legacy-archival dance not separately run (proportional — this change
      *removes* manifest complexity to match other entries; the unit suite covers those paths).
- 7b full-roster matrix recommended (manifest changed) but out-of-band — not a release prerequisite.

---

## 1.3.1 — creative-world void/fall-death fix (2026-08-30)

- Target version: `1.3.1 (patch)` — bugfix on top of the shipped `1.3.0` (creative world +
  inventory + native menu).
- Scope: creative-managed worlds could kill a player who fell into the void — creative players
  can break the superflat floor's bedrock, and void damage kills even in creative gamemode. Two
  new `creative-world` config options, both default **on**, enforced in `CreativeWorldListener`:
  `void-protection` (teleport a player who drops below the world floor back to the creative
  world's spawn and cancel the VOID damage cause) and `protect-floor` (stop the bedrock floor from
  being broken in the first place). No other source or config changes.
- Autonomy: `autonomous` (carried from the header above).
- Branch: `fix/creative-void-protection-1.3.1`.

### Gate 4 — Compatibility
- [x] Compiled Java 25 against Paper `26.1.2` build 74; embedded `plugin.yml` `api-version: '26.1'`
      (verified in shaded JAR). No new dependencies added; `softdepend: [floodgate]` unchanged.
- [x] Geyser/Floodgate/ViaVersion safety: the fix is entirely server-side event handling
      (teleport, cancel VOID `EntityDamageEvent`, cancel bedrock `BlockBreakEvent`) with **no new
      player-facing input surface** — no chat prompts, no forms, no inventory UI, no protocol
      assumptions. Rescue is identity- and protocol-agnostic, so it behaves identically for Java,
      Floodgate-linked, and ViaVersion-bridged Bedrock clients.

### Gate 5 — External services
- [x] N/A — no network/endpoint/integration code touched. The change adds only Bukkit event
      handlers and a pure decision class.

### Gate 6 — Tests and build
- [x] `mvn clean verify` → **BUILD SUCCESS**, `Tests run: 127, Failures: 0, Errors: 0, Skipped: 0`.
      New pure-logic coverage: `VoidProtectionTest` (5 tests — `belowSafeThreshold` boundary incl.
      exactly-at-floor, shipped scenario; `isProtectedFloor` bedrock vs non-floor) +
      `CreativeWorldSettingsTest` (defaults-on, explicit-false honored for both new keys).
- [x] Shaded JAR inspected: `target/worldcrud-1.3.1.jar` (142664 B); embedded `plugin.yml` shows
      `version: '1.3.1'`, `main: org.xpfarm.worldcrud.WorldCRUDPlugin`, `api-version: '26.1'`,
      `softdepend: [floodgate]`, commands/permissions intact. No `original-*` shipped; no server
      API (Paper/Bukkit) or secret-bearing file bundled.

### Gate 7a — single-plugin runtime verification
- [x] Disposable Legendary stack (`scripts/test-stack.sh up` → `rcon` → `down`), JAR
      `worldcrud-1.3.1.jar`. Paper `Done (15.416s)`; Java port served a real Minecraft handshake
      (Paper 26.1.2, protocol 775). `rcon "plugins"` → all four **green**: `floodgate`,
      `Geyser-Spigot`, `ViaVersion`, `WorldCRUD` — the whole cross-play stack started together.
- [x] Clean enable: `Enabling WorldCRUD v1.3.1` → `Creating shared creative world 'creative'
      (superflat)` → `WorldCRUD plugin enabled successfully!`. Zero SEVERE/ERROR/Exception from
      WorldCRUD (and none stack-wide). No leaked secrets in logs.
- [x] Substrate the fix acts on, verified live: `worldcrud info creative` → **Type: FLAT**,
      **Spawn: 0.0, -60.0, 0.0**. Spawn Y (−60) is above the world floor (minHeight −64), so the
      rescue teleport target is itself safe (`belowSafeThreshold(-60,-64)` = false) — runtime
      confirmation that the void-rescue re-entrancy terminates in one hop for the shipped world.
- [x] `worldcrud reload` → `Configuration reloaded successfully` — confirms the protection flags
      are read from live config (the `/worldcrud reload` path the handlers rely on).
- [x] Stack torn down, slot lease released (`stack down, slot released`).

**Gate 7a could NOT reach (headless; no client attaches) — PLAY-TEST OBLIGATION for gate 12:**
- The actual void rescue firing: a player breaking the bedrock floor and falling below −64, then
  being teleported back to spawn with VOID damage cancelled. `onPlayerMove` / `onEntityDamage`
  are player-driven events no RCON command can trigger.
- The bedrock-floor break being cancelled (`onBlockBreak`) in-world by a creative player.
- Both need a real Java client on `play.xpfarm.org` (Bedrock untested per the original report).
  The pure threshold/floor decision logic IS unit-tested (`VoidProtectionTest`, 5 tests); only the
  live event wiring awaits a client.

### Gate 7b — ecosystem matrix
- [x] NOT RUN (out-of-band, not required for release): this patch changes no updater manifest
      entry and does not bump the Paper/Geyser/Floodgate/ViaVersion baseline.

### Gate 7b — ecosystem matrix
- [ ] Not yet recorded — expected NOT RUN (patch does not touch the updater manifest or the
      shared Paper/Geyser/Floodgate/ViaVersion baseline).

### Gate 8 — CI/CD
- [x] `origin/main` fast-forwarded `645bd79..df13c66` (carrying the unpushed `8682b4c` doc
      reconciliation, as intended). Main-branch Actions run `33325548447` = **completed / success**
      on `df13c66` — recorded before tagging.

### Gate 9 — Release `v1.3.1`
- [x] Version `1.3.1` matches `pom.xml`, embedded `plugin.yml` (`version: '1.3.1'`), and the tag.
- [x] Annotated tag `v1.3.1` on `df13c66`; tag Actions run `33325616735` = **completed / success**.
- [x] Release published: `v1.3.1`, draft=false, prerelease=false. Assets: exactly
      `worldcrud-1.3.1.jar` (142664 B) + `SHA256SUMS.txt`; no `original-*`.
- [x] `sha256sum --check SHA256SUMS.txt` → `worldcrud-1.3.1.jar: OK`.
- Release URL: https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.3.1

### Gate 10 — Updater
- [x] No manifest edit needed. Existing `plugins.json` entry is correct and unpinned:
      `repo: carmelosantana/minecraft-worldcrud`, `destination: worldcrud.jar` (unique),
      `asset_regex: ^worldcrud-[0-9].*\.jar$` (anchored — matches `worldcrud-1.3.1.jar`, excludes
      `original-*`), `legacy_globs: [worldcrud-[0-9]*.jar]`, no `pin` → resolves latest stable.
- [x] `python3 -m json.tool plugins.json` valid; updater unit suite `11 tests … OK`.
- [x] Disposable-sandbox behaviors (WorldCRUD-only manifest, all three paths sandboxed, then
      discarded): fresh → `would install v1.3.1`; real → `installed v1.3.1`; repeat →
      `already current (v1.3.1)`; destination replacement backed up (`worldcrud.jar.*.bak`);
      legacy `worldcrud-1.2.0.jar` archived (`worldcrud-1.2.0.jar.*.legacy.bak`). Checksum verify
      runs implicitly on real install; endpoint/download/checksum failure paths covered by the unit
      suite. No commit/push to the updater repo (no change to enroll).

### Gate 11 — Deployment readiness
- [x] Enrolled and ready for updater pickup. Deployment is out-of-band (the production server
      installs an enrolled plugin on its next recreation); no operator deployment evidence relayed
      to this toolkit. Not a gate; not blocking.

### Gate 12 — Handoff — four states (2026-08-30)
- **Source**: `carmelosantana/minecraft-worldcrud`, `origin/main` @ `df13c66` (fast-forwarded
  `645bd79..df13c66`, carrying the prior unpushed `8682b4c` doc reconciliation). Post-release
  doc-evidence commits (gates 8-10, 12) live on branch `fix/creative-void-protection-1.3.1` and
  are fast-forwarded onto `main` at the end of this pass.
- **Published**: tag `v1.3.1` on `df13c66`; release draft=false/prerelease=false. main run
  `33325548447` = success (pre-tag); tag run `33325616735` = success. Assets: exactly
  `worldcrud-1.3.1.jar` + `SHA256SUMS.txt` (no `original-*`); `sha256sum --check` = OK.
  URL: https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.3.1
- **Updater**: `plugins.json` entry unchanged and correct — `destination: worldcrud.jar`,
  `enabled` (absent → true), **no pin** → resolves latest (`v1.3.1`). Disposable-sandbox dry-run
  resolved and installed `v1.3.1`; no manifest commit needed.
- **Deployed**: enrolled; **deployment state unknown to this toolkit** (no operator evidence relayed).

**Client play-test obligation (owner: Carmelo Santana; target: on/before 2026-09-13, next
`play.xpfarm.org` play-test after pickup):** gate 7a is headless, so the *live* fix behaviors are
unverified by a client and must be play-tested on a real **Java** client (Bedrock untested per the
original report):
  1. Break the bedrock floor of the `creative` world and fall below Y=-64 → player is teleported
     back to spawn and takes **no** void death (VOID damage cancelled).
  2. Attempt to break a bedrock floor block → the break is cancelled (with `protect-floor: true`).
  3. Also confirm `play.xpfarm.org` Java + Bedrock reachability during the test.
  The pure threshold/floor decision logic IS unit-tested (`VoidProtectionTest`, 5 tests); only the
  event wiring awaits a client.

**Known limitations:** floor protection is BEDROCK-via-`BlockBreakEvent` only (out-of-band edits
like WorldEdit `//set` bypass it — void rescue covers any resulting hole regardless). A future
creative-managed world whose spawn is at/below its own `minHeight` could recurse on rescue —
impossible for the shipped FLAT world (spawn Y=-60, runtime-confirmed); guard only if a
geobrot/skyblock creative world with an unusual spawn lands later.
**Config changes:** `config.yml` `creative-world` gains `void-protection: true` and
`protect-floor: true` (both default on). `plugin.yml`: version only. No Compose/manifest change.
**Migration:** none — no data/permission/config-key renames. Configs lacking the two new keys get
the protected default automatically (safe). **Rollback:** to revert, pin the updater entry to
`"pin": "v1.3.0"` and commit/push `plugins.json`; production reverts on its next recreation.
Without a pin the updater re-installs latest (`v1.3.1`). **Follow-up owner:** Carmelo Santana.
**Skipped matrix (7b):** not run — out-of-band; this patch changed no updater manifest entry and
no Paper/Geyser/Floodgate/ViaVersion baseline. A clean gate-12 here does NOT imply a roster-wide
matrix run.

- [x] Handoff recorded in this plugin checklist (four states, play-test obligation, rollback,
      limitations, migration/config notes, follow-up owner).
- [x] Handbook `CURRENT_STATE.md` reconciled (operator-directed): WorldCRUD release row → `v1.3.1`,
      `Verified on` date bumped to `2026-08-30` (scoped honestly — WorldCRUD verified this pass; the
      concurrent-pass rows Flashlight/TNT Library/Tuesday Twister were committed but flagged as not
      independently re-verified here). Committed as `b00ef95` in `xpfarm-plugin-toolkit`, staging
      **only** `CURRENT_STATE.md`; the unrelated `bin/xpfarm-test-stack` WIP was left uncommitted.
      Not pushed (repo is local-only).

---

## Integrated release (`1.3.0`) — combined-integration evidence (2026-08-30)

Milestones 2 and 4 — divergent siblings off M1, each having independently bumped to `1.3.0` — were
integrated onto one release branch off `main` and reconciled into a single coherent `1.3.0`. M1's
`1.2.0` is already shipped (annotated tag `v1.2.0` on origin at `4641ba3`), so the combined M2+M4
release is correctly `≥ 1.3.0`; `1.3.0` was chosen (both siblings' own target) and `pom.xml`, README,
and CHANGELOG were made to agree. Merge order: M1 (already the branch base) → M2 (clean) → M4.

**Merge conflicts resolved (3):**
- `WorldCRUDCommand.java` tab-complete list → union of M1 subcommands + M2 `reconnect`/`forget` + M4 `menu`.
- `CHANGELOG.md` → one unified `[1.3.0]` section covering M2 + M4; historical `[1.2.0]` (M1, shipped) kept.
- **Semantic (not textual) break:** the auto-merge kept M2's added `WorldManager.generatorFor(...)` while
  applying M4's deletion of the `SKYBLOCK_GENERATOR` constant (M4 centralized generator ids into the new
  `WorldGenerators` registry to add FLAT). Fixed by delegating `generatorFor` → `WorldGenerators.idFor`,
  which correctly handles SKYBLOCK_CLASSIC **and** FLAT during reconnect/adopt. Caught by `mvn verify`.

### Gate 6 — combined tests and build — PASS
- [x] `mvn clean verify` (Java 25, Paper 26.1.2): **100 tests, 0 failures, 0 errors, 0 skipped**, 17 test
      classes spanning all three milestones (M1 WorldFolders/Registry/Entry/Logout/ParseDifficulty/
      PlayerLookup; M2 WorldMarker/WorldReconciler/WorldManager; M4 Creative/Menu/MenuConfig/MenuItem/
      ChestRenderer/Inventory/PluginDescriptor/WorldTypes). Shaded `worldcrud-1.3.0.jar` built; `WorldTypes`
      = `NORMAL, SKYBLOCK_CLASSIC, FLAT`; Floodgate + Cumulus `provided` (never shaded).
- [x] Whole-branch integration review (opus, adversarial) → **READY TO MERGE**; no further merge-seam
      bugs; no blocking correctness/security/concurrency defects. Two **Minor** notes deferred (pre-existing
      M4, out of scope for an integration-only pass): a synchronous `inventories.yml` write on every ordinary
      join, and `MenuService.select` not re-checking `worldcrud.menu` at activation.

### Gate 7a — combined single-plugin runtime verification — PASS (all three milestones coexist)
Disposable Legendary stack via `scripts/test-stack.sh` (image
`05jchambers/legendary-minecraft-geyser-floodgate:latest`), Paper `Done (14.780s)!`, Java port answered a
real handshake (`Paper 26.1.2 | protocol 775`, `0/20`), RCON `plugins` listed all four **green**: floodgate,
Geyser-Spigot, ViaVersion, WorldCRUD `1.3.0`. **Zero WorldCRUD SEVERE/exceptions across both boots.**

- [x] `onEnable`: `World registry ready: 3 registered, 3 adopted, 0 auto-loaded, 0 missing`, then
      `Creating shared creative world 'creative' (superflat)`, then `enabled successfully`.
- [x] **M4 creative world genuine superflat, verified block-by-block** (RCON `execute if block` into
      `minecraft:creative`): bedrock @ y=-64, dirt @ -63/-62, grass_block @ -61, **air** @ -60/-55/0/60,
      and stone @ -61 → **Test failed** (no vanilla stone leak — M4's generation-noise fix holds in the
      integration). `info creative` → Type `FLAT`, spawn `0.0, -60.0, 0.0`.
- [x] **M1 restart survival + auto-load.** Created `testpersist` (NORMAL, border 500), `ghosttest`
      (NORMAL), `flattest` (FLAT); `create voidtest VOID` rejected (`Valid types: NORMAL, SKYBLOCK_CLASSIC,
      FLAT`). Restarted Paper against the same volume: `World registry ready: 7 registered, 0 adopted, 3
      auto-loaded, 1 missing`; `list` showed testpersist/flattest/creative survived; `info testpersist` →
      `World Border: 500 blocks radius` persisted; creative **not** re-created (auto-loaded) and still
      superflat post-restart (grass @ -61, air @ -60). Worlds resolve under the Paper dimension layout
      `world/dimensions/minecraft/<name>` via M1's `WorldFolders`.
- [x] **M2 reconnect/forget.** `ghosttest`'s folder was deleted offline before restart; post-restart
      `reconnect` → `Missing worlds (folder gone) — flagged, NOT removed: ghosttest`; `forget ghosttest` →
      `Forgot 'ghosttest': removed from the registry`; `list` confirmed it gone. Baseline `reconnect` on a
      clean registry → `Registry and disk are in sync`. Core guard: `forget world` → refused.
- [x] **M4 menu gating.** `worldcrud menu` from console → `Only a player can open the world menu.`
- [x] Stack torn down (`down`), slot lease released, no containers left.
- [ ] **Not exercised (gate-7a limits, deliberately unchecked):** live gamemode/inventory swap on a real
      player join/world-change, anti-dupe survival-restore on quit-in-creative, the menu-opener item
      give/right-click-open, and Bedrock Cumulus form rendering — all need a real client join (no client
      attaches to the headless stack). The pure logic is unit-tested; the live surfaces are **gate-12
      play-test obligations** for the team on `play.xpfarm.org`.

### Gate 7b — ecosystem matrix — NOT RUN (out-of-band, not a release prerequisite)
- Integration adds Floodgate/Cumulus as `provided` soft deps and bumps `1.2.0`→`1.3.0`; it does **not**
  change the updater manifest destination/regex nor the shared Paper/Geyser/Floodgate/ViaVersion baseline,
  so no matrix trigger fired. Left for the next out-of-band matrix pass.

### Gate 8 — CI/CD — PASS
- [x] Integration branch fast-forwarded onto `main` (`c807a22`→`788e3d6`, operator-approved). The
      `main`-branch Actions run for `788e3d6` completed `success` (run `33313808798`) **before** tag
      `v1.3.0` was created — no tag against a red/in-flight run.

### Gate 9 — Release `v1.3.0` — COMPLETE
- [x] Semantic version matches POM (`1.3.0`), embedded `plugin.yml`, and the `v1.3.0` tag.
- [x] Annotated tag `v1.3.0` on verified commit `788e3d6`, pushed; tag Actions run `33313850865` completed
      `success`. GitHub release published `draft=false`, `prerelease=false` (`github-actions[bot]`):
      https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.3.0
- [x] Exactly one updater-matching JAR (`worldcrud-1.3.0.jar`) + `SHA256SUMS.txt`; no `original-*` asset.
- [x] Downloaded assets pass `sha256sum --check` — `worldcrud-1.3.0.jar: OK`.
- [x] `CURRENT_STATE.md` § Active Plugin Releases release cell updated to `v1.3.0` (local handbook).
      **Rollback:** delete tag/release `v1.3.0` and re-point `main` to `c807a22` (v1.2.0) if needed;
      `worlds.yml`/`inventories.yml` are additive (new fields ignored by 1.2.0), no destructive migration.

### Gate 10 — Updater — PASS (no manifest change needed)
- [x] WorldCRUD already enrolled in `carmelosantana/minecraft-plugin-updater` `plugins.json`:
      `repo: carmelosantana/minecraft-worldcrud`, `destination: worldcrud.jar`, anchored
      `asset_regex: ^worldcrud-[0-9].*\.jar$` (selects `worldcrud-1.3.0.jar`, excludes `original-*`),
      `legacy_globs: [worldcrud-[0-9]*.jar]`, unpinned → follows latest stable. Version bump needs **no
      manifest edit**, so no commit to the updater repo this pass.
- [x] `python3 -m json.tool plugins.json` OK; updater unit suite `11 tests OK`.
- [x] Disposable-sandbox verification (state-file + backup-dir also sandboxed; never `/minecraft`):
      dry-run → `WorldCRUD: would install v1.3.0`; real install → `installed v1.3.0; archived legacy JARs:
      worldcrud-1.2.0.jar`; installed `worldcrud.jar` sha256 **matched the release asset exactly**; repeat
      run → `already current (v1.3.0)` (no-op); legacy 1.2.0 JAR moved to backups. Sandbox discarded.
- [x] Endpoint/download/checksum-failure fail-open behavior covered by the updater's own unit tests.
- Matrix (7b) not re-triggered: the manifest did not change; recommendation deferred to the next
  out-of-band pass.

### Gate 11 — Deployment readiness — ENROLLED & READY FOR PICKUP (not deployed)
- [x] Release `v1.3.0` sound (gate 9); manifest entry live on `carmelosantana/minecraft-plugin-updater`
      `origin/main` (updater checkout clean and level with `origin/main`), anchored regex, unpinned →
      resolves latest stable `v1.3.0`; gate 10 complete; status `active`.
- [ ] **Deployed to production:** not confirmed — no operator evidence relayed. Deployment is updater
      pickup on the production server's next recreation, outside this toolkit. Enrolled ≠ deployed.

### Gate 12 — Handoff — RECORDED (handbook commit blocked by concurrent work — see note)

Four states for WorldCRUD `1.3.0`, kept distinct:
- **Source:** `carmelosantana/minecraft-worldcrud`, `main` at `788e3d6` (integration of M1→M2→M4 off
  `main`; worktree clean). Local `main` ref in the primary checkout was stale at `1.1.2`; `origin/main`
  now `788e3d6`.
- **Published:** annotated tag `v1.3.0` on `788e3d6`; main-branch run `33313808798` and tag run
  `33313850865` both `completed/success`; GitHub release `v1.3.0` stable/non-draft with exactly
  `worldcrud-1.3.0.jar` + `SHA256SUMS.txt` (no `original-*`), `sha256sum --check` = `OK`.
- **Updater:** `plugins.json` entry live on `carmelosantana/minecraft-plugin-updater` `origin/main`,
  `destination: worldcrud.jar`, anchored regex, `enabled` (default), **no pin** → resolves latest stable
  `v1.3.0`. No manifest edit this pass (bump needs none). Sandbox dry-run/install/no-op/legacy-archival all
  verified; installed JAR sha256 matched the release asset.
- **Deployed:** **unknown to this toolkit.** No operator evidence relayed. Deployment is updater pickup on
  the production server's next recreation, outside this toolkit's visibility. Enrolled ≠ deployed.

**Client play-test obligation** (deferred from gate 7a — no client attaches to the headless stack; owner
**Carmelo Santana**, target on next `play.xpfarm.org` session): the live **gamemode + inventory swap** on a
real join/world-change into `creative`; the **anti-dupe survival-restore** on quit-while-in-creative; the
**menu-opener compass** give + right-click-to-open; and **Bedrock Cumulus form rendering** of the world-jump
menu for a Geyser/Bedrock client. The pure logic behind each is unit-tested (100 tests) and the headless
runtime is green; only the rendered/live-join surfaces remain.

**Known limitations / follow-up** (owner **Carmelo Santana**): two Minor review findings deferred as
out-of-scope for an integration-only pass — a synchronous `inventories.yml` write on every ordinary join
(`PlayerEventListener`→`WorldInventoryService.setCurrentProfile`), and `MenuService.select` not re-checking
`worldcrud.menu` at activation. Neither is a release blocker; both are pre-existing M4 behavior.

**Migration / rollback.** `worlds.yml`/`inventories.yml` changes are additive (1.2.0 ignores unknown
fields); no destructive migration. Rollback: delete release+tag `v1.3.0` and re-point `main`/updater to
`v1.2.0` (`4641ba3`); rollback takes effect on the production server's next recreation, outside this toolkit.

**7b ecosystem matrix:** not run this pass (no updater-manifest change, no stack-baseline bump); remains
out-of-band and was not a release prerequisite.

> **Handbook commit BLOCKED (reported, not resolved).** `xpfarm-plugin-toolkit/CURRENT_STATE.md` was already
> dirty with **another session's uncommitted work** before this pass (new release rows for Flashlight, TNT
> Library, Tuesday Twister; a WIP `bin/xpfarm-test-stack` GitHub-token change; an unpushed `b944e0d` "The Box"
> handoff commit). Per the handoff skill's concurrency rule, this pass did **not** fold that work into a
> commit. The WorldCRUD release row was updated to `v1.3.0` in the working tree; committing the handbook and
> recording the full four-state/play-test prose there awaits human reconciliation of the concurrent edits.
> (The toolkit repo also has a configured remote, contra the suite's "local-only" assumption — it was **not**
> pushed either way.)

---

## Milestone 2 (`1.3.0`) — dev-cycle evidence (2026-08-29)

Built to the decided overhaul spec (`.scratch/worldcrud-overhaul/` issue #05; CONTEXT.md glossary for
*reconnect* / *orphaned* / *missing* / *marker file* / *forget*) via the `/sdd opus` flow: opus
implementer (TDD, small commits) + an adversarial opus whole-branch review whose findings were all
addressed, then gate-7a runtime verification on a disposable Legendary stack. Branch
`claude/festive-kepler-d07111` off M1's branch `claude/practical-hugle-3756f1` (M1 is unmerged, so M2
builds directly on the M1 registry/resolver). **Not pushed, not tagged, not released** (release out of
scope for this run).

**What M2 delivered:** the Reconnect feature — a manual `/worldcrud reconnect` that reconciles the
registry against disk with three jobs: **adopt** orphaned folders (on disk, not registered),
**correct** an adopted world's type/generator (admin arg or a marker file), and **surface missing**
registry worlds (folder gone). Detection reuses M1's layout-aware `WorldFolders` resolver
(`level.dat`-based, classic + Paper dimension layout), groups `<name>_nether`/`<name>_the_end` with
their base, and skips core dimension folders. WorldCRUD now writes a `worldcrud-marker.yml`
(type + generator id) into every world folder it **creates** so reconnect auto-detects plugin-made
worlds. Non-destructive and report-first: reconnect only loads + registers (never deletes/moves);
**missing** worlds are flagged and never auto-purged; a separate `/worldcrud forget <name>` removes a
missing entry. Permission `worldcrud.admin`; tab-completion lists orphaned + missing names.

New classes: `WorldMarker`, `WorldReconciler`, `ReconnectReport`. Changed: `WorldManager` (marker write
on create; `scanForReconnect`/`adoptOrphan`/`correctType`/`reconnectWorld`/`forgetWorld`),
`WorldCRUDCommand` (`reconnect`/`forget` handlers, help, tab-completion). 5 commits,
`4641ba3..HEAD`.

### Gate 4 — Compatibility — PASS
- [x] Java 25 / Paper 26.1.2 build 74 compile succeeds. `mvn clean verify` green.
- [x] `plugin.yml` `api-version` stays `'26.1'`; version bumped `1.2.0` → `1.3.0` (M1's 1.2.0 is
      unreleased; M2 is a distinct feature milestone, so it takes the next minor). Verified embedded in
      `target/worldcrud-1.3.0.jar` (`version: '1.3.0'`, `api-version: '26.1'`).
- [x] Dependencies unchanged (paper-api `provided`, junit `test`); no new hard/soft depends.
- [x] Geyser/Floodgate/ViaVersion review: `reconnect`/`forget` take a `CommandSender` with no
      `instanceof Player` assumption (RCON/console-drivable — exercised live over RCON); no chat-only
      flows; no new player-name resolution; no Geyser API called. `correctType` moves players to the
      primary spawn before an unload, Bedrock-safe.

### Gate 5 — External services — N/A
- [x] None. No network/endpoint code added or present.

### Gate 6 — Tests and build — PASS
- [x] `mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS, 98 tests, 0
      failures/errors/skipped** (was 70 at M1; +28: `WorldMarkerTest` 11, `WorldReconcilerTest` 17,
      `WorldManagerTest` +1 `generatorFor`, minus overlaps). New suites are pure/server-free (TDD,
      red-first): `WorldMarkerTest` (map round-trip, write/read via @TempDir, corrupt/empty/unknown
      marker → null so a damaged marker can never downgrade a skyblock world), `WorldReconcilerTest`
      (orphan detection both layouts, `_nether`/`_the_end` grouping, core-dimension skip, marker-based
      type, missing/loaded/present classification, mismatch detection incl. the corrupt-marker
      regression).
- [x] `PluginDescriptorTest` still green (api-version 26.1, `worldcrud` command, admin/teleport nodes).
- [x] Releasable JAR inspected: `target/worldcrud-1.3.0.jar` embeds `version: '1.3.0'`,
      `api-version: '26.1'`, main `org.xpfarm.worldcrud.WorldCRUDPlugin`.

### Gate 7a — single-plugin runtime verification — PASS (with the limits below)
Disposable Legendary stack via `scripts/test-stack.sh up` (shared rig; image
`05jchambers/legendary-minecraft-geyser-floodgate:latest`) on the built `worldcrud-1.3.0.jar`.

- [x] Paper, Geyser, Floodgate, ViaVersion start together. Paper `Done (15.462s)!`; Java port answered
      a real handshake (`Paper 26.1.2 | protocol 775`, `0/20`); RCON `plugins` listed all four **green**
      including WorldCRUD `1.3.0`. Zero WorldCRUD exceptions/SEVERE across the whole run.
- [x] **Marker written on create, in the Paper dimension layout.** `/worldcrud create m2normal NORMAL`
      and `/worldcrud create m2sky SKYBLOCK_CLASSIC` wrote `worldcrud-marker.yml` into
      `/minecraft/world/dimensions/minecraft/m2normal/` and `.../m2sky/` — confirming worlds live under
      `<container>/<primary>/dimensions/minecraft/<name>`, not the container top level, and the marker
      lands via `world.getWorldFolder()`. `m2sky` marker recorded `type: SKYBLOCK_CLASSIC`,
      `generator: SKYBLOCK_CLASSIC`.
- [x] **Orphan adoption with marker-based type auto-detection.** A folder copied to
      `.../dimensions/minecraft/m2skyorphan` (not in the registry, carrying its skyblock marker) was
      found by `/worldcrud reconnect` and adopted as `SKYBLOCK_CLASSIC (from marker)`, loaded, and
      persisted to `worlds.yml` with its generator — proving the scan reuses the layout-aware resolver
      (found an orphan under the dimension root, not the top level).
- [x] **Type correction via admin arg.** A markerless orphan `m2fixme` adopted as NORMAL, then
      `/worldcrud reconnect m2fixme SKYBLOCK_CLASSIC` corrected it — `worlds.yml` flipped to
      `SKYBLOCK_CLASSIC` + `generator: SKYBLOCK_CLASSIC`, world reloaded with its generator. Folder
      preserved (non-destructive).
- [x] **Core-world guard (review finding C1).** `/worldcrud reconnect world SKYBLOCK_CLASSIC` and
      `... world_nether SKYBLOCK_CLASSIC` were both refused ("core world; its type is never changed by
      reconnect"); `worlds.yml` core entries stayed `NORMAL`.
- [x] **Missing surfaced, never auto-purged; forget removes it.** A ghost registry entry (folder
      absent) injected into `worlds.yml` + restart: boot logged `World 'm2ghost' is registered but its
      folder is missing; skipping (left for reconnect)` and `1 missing (skipped)` — enable did not fail.
      `/worldcrud reconnect` surfaced it under "Missing worlds … flagged, NOT removed" and left the
      entry in `worlds.yml`; `/worldcrud forget m2ghost` removed it (entry gone); a re-scan reported
      "Registry and disk are in sync."
- [x] **forget guards.** `forget m2normal` (present) refused with "not missing … use delete";
      `forget world` (core) refused; `forget nosuchworld` → "not in the registry."
- [ ] **Not exercised (gate-7a limits, left unchecked deliberately):** no real Java/Bedrock client
      joined the headless stack, so the in-game world *contents* after a skyblock correction (new
      chunks generating as void/island) and any Bedrock-client rendering were not visually confirmed —
      the registry/generator wiring and command outputs were verified over RCON. A gate-12 play-test
      obligation on `play.xpfarm.org`.

### Known limitations (M2)
- **Adopted orphans load with `NORMAL` environment and their grouped `<name>_nether`/`<name>_the_end`
  dimensions are not separately registered** (the marker records type/generator, not environment).
  Spec-consistent (dimensions are grouped with the base world), but an externally-copied multi-dimension
  world's extra dimensions stay dormant. Documented, not a defect.
- **`correctType` reattaches the generator on reload but cannot regenerate already-generated chunks** —
  only new chunks use the reattached generator. The success message says so.
- **Runtime apply paths** (`adoptOrphan`/`correctType`/`forgetWorld`) use Bukkit statics and are
  runtime-verified above, not unit-tested (no MockBukkit in this project); the pure discovery/marker
  logic is unit-tested.

### Gates 7b–12 — NOT PERFORMED (out of scope this run)
- [ ] Unpushed local branch; no matrix run, tag, release, updater edit, or deployment. **Rollback:** the
      branch is isolated. The only new persisted state is `worldcrud-marker.yml` files inside worlds
      WorldCRUD creates (inert to other tools) and `worlds.yml` entries; removing the plugin leaves
      worlds on disk (Paper still owns them).

---

## Milestone 4 (`1.3.0`) — dev-cycle evidence (2026-08-29)

Built to the decided overhaul spec (`.scratch/worldcrud-overhaul/` issues #07 creative world, #08
native menu) via the `/sdd opus` flow (opus implementer + opus whole-branch reviewer), TDD with
small commits. Branch `claude/worldcrud-m4-creative-menu` off M1's branch
`claude/practical-hugle-3756f1` (M4 is independent of M2; both build on M1). **Not pushed, not
tagged, not released** (out of scope this run).

**Whole-branch opus review:** confirmed the Geyser/Floodgate isolation (only `FloodgateBridge` +
`BedrockFormRenderer` import `org.geysermc.*`, both guarded; both deps `provided`/unshaded), the FLAT
generator, command gating after removing the command-level permission, and `buildEntries` purity. It
surfaced one **BLOCKER** — the anti-dupe guarantee relied on an in-memory profile flag, so a
`/reload`-then-logout or a crash-rejoin could leak creative items into survival — which was **fixed**
by persisting the active-profile marker write-through in `inventories.yml` and making join
reconciliation marker-aware via the pure, unit-tested `WorldInventoryService.reconcileJoin` (never
captures creative content as survival). Two lesser findings (skip per-world permission registration
for dim children; cancel `InventoryDragEvent` as defense-in-depth) were also applied.

**What M4 delivered:** (A) a shared superflat creative world — a real `FLAT` generator/type restored
to `WorldTypes` (canonical set now NORMAL, SKYBLOCK_CLASSIC, FLAT), a `WorldGenerators` seam that
reattaches skyblock/flat generators from the M1 registry, `CreativeWorldService` (auto-create +
register on first enable, calm-builder env: peaceful/no-PvP/no-fire/frozen-day/clear, sticky-logout
opt-out), a `WorldInventoryService` per-profile inventory + prior-gamemode store (`inventories.yml`,
write-through) so creative items never leak into survival, `PlayerEventListener` extended to force
CREATIVE + swap inventory on entering / restore on leaving (world-change, join, quit), and a
`CreativeWorldListener` cancelling explosions. (B) a build-fresh Bedrock-first native menu — own lean
renderer (`render/` MenuRenderer + WorldSelectionSink seams, paged `ChestMenuRenderer`, Cumulus
`BedrockFormRenderer`, and the Floodgate-isolation trio BedrockBridge/FloodgateBridge/NoopBridge +
BedrockRendererFactory + MenuText), `MenuService` (content from the registry, dims excluded,
per-world permission + visibility + icon, direct in-process teleport), `menu/` model + `MenuConfig`,
a compass menu-opener item (`menuitem/`, kid-safe), and a `/worldcrud menu` command.

### Gate 4 — Compatibility — PASS
- [x] Java 25 / Paper 26.1.2 build 74 compile succeeds; `mvn clean verify` green. `api-version '26.1'`
      unchanged; version `1.2.0` → `1.3.0`.
- [x] Dependencies: **Floodgate API `2.2.5-SNAPSHOT` + Cumulus `1.1.2` added as `provided`** (opencollab
      repo), never shaded — the releasable JAR bundles no `org.geysermc.*`/`org.bukkit`/`io.papermc`
      classes (verified by `unzip -l`). `plugin.yml` gains `softdepend: [floodgate]` so it loads before
      WorldCRUD when present and the plugin still enables when absent.
- [x] Geyser/Floodgate safety: the only two files importing `org.geysermc.*` are `FloodgateBridge` and
      `BedrockFormRenderer`, both constructed exclusively behind a runtime Floodgate-present guard
      (`BedrockBridge.create` / `BedrockRendererFactory.create`); the `MenuRenderer`/`BedrockBridge`/
      `WorldSelectionSink`/`NoopBridge` seams name no Geyser type, so the plugin loads without Floodgate
      (chest menu for everyone). Server-side gamemode/inventory swap works for Bedrock + Java; teleport
      keyed off Bukkit world names, no chat-only flows. Mirrors the proven `xpfarm-pizza` pattern.

### Gate 5 — External services — N/A
- [x] None. No network/endpoint code added (Floodgate/Cumulus are local server APIs, form rendering only).

### Gate 6 — Tests and build — PASS
- [x] `mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS, 92 tests, 0
      failures/errors/skipped** (up from 70). New pure-logic suites (TDD, red-first): `WorldTypesTest`
      updated for FLAT; `WorldInventoryServiceTest` (gamemode parse + the `reconcileJoin` anti-dupe
      decision from the review fix); `CreativeWorldSettingsTest`
      (creative config parse + isCreativeWorld); `menu/MenuConfigTest` (menu config + item spec + slot
      clamp); `MenuServiceTest` (dim exclusion, permission/visibility/loaded filters, order, icon
      resolution, per-world permission); `render/ChestMenuRendererTest` (pagination arithmetic);
      `menuitem/MenuItemServiceTest` (material resolution).
- [x] `PluginDescriptorTest` extended: asserts the `worldcrud.menu` permission is declared and defaults
      to `true`, and that `softdepend` includes `floodgate`.
- [x] Releasable JAR inspected: `target/worldcrud-1.3.0.jar` embeds `version: '1.3.0'`,
      `api-version: '26.1'`, `softdepend: [floodgate]`, main `org.xpfarm.worldcrud.WorldCRUDPlugin`;
      no provided-scope library classes shaded in (51 own classes only).

### Gate 7a — single-plugin runtime verification — PASS (with the limits below)
Two disposable Legendary stack runs via `scripts/test-stack.sh` (image
`05jchambers/legendary-minecraft-geyser-floodgate:latest`), the second on the fixed jar after a
generation bug was caught and fixed (see below).

- [x] Paper, Geyser, Floodgate, ViaVersion start together. Paper `Done (14.6s)!`; Java port answered a
      real Minecraft handshake (`Paper 26.1.2 | protocol 775`, `0/20`). RCON `plugins` listed all four
      **green**: floodgate, Geyser-Spigot, ViaVersion, WorldCRUD `1.3.0`. Zero WorldCRUD
      exceptions/SEVERE across all boots.
- [x] **Creative world auto-created + registered on first enable.** `onEnable` logged `World registry
      ready: 3 registered, 3 adopted …` then `Creating shared creative world 'creative' (superflat).`
      `worldcrud info creative` → Type `FLAT`, spawn `0.0, -60.0, 0.0`. `worlds.yml` persisted the
      creative entry as `type: FLAT, generator: FLAT, difficulty: PEACEFUL, auto-load: true`; the
      sticky-logout opt-out `sticky-logout.worlds.creative.enabled: false` was written to `config.yml`.
- [x] **Genuine superflat verified block-by-block** (RCON `execute if block` probes into
      `minecraft:creative`): bedrock at y=-64, dirt at -63 and -62, grass at -61, and **pure air** at
      -60/-55/0/60 — no vanilla stone anywhere.
- [x] **Restart persistence.** Restarting Paper against the same volume logged `World registry ready: 4
      registered, 0 adopted, 1 auto-loaded, 0 missing` with **no** "Creating shared creative world" line
      (already registered → auto-loaded, generator reattached); post-restart probes still showed grass at
      -61 and air at -60 (flat, not regenerated to stone).
- [x] **FLAT create + unknown-type rejection.** `worldcrud create flattest FLAT` succeeded and persisted
      `generator: FLAT`; `worldcrud create voidtest VOID` → `Unknown world type: VOID / Valid types:
      NORMAL, SKYBLOCK_CLASSIC, FLAT`. `worldcrud menu` from console → `Only a player can open the world
      menu.` (player-only guard).
- [x] **Generation bug caught and fixed at this gate.** The first run showed stone above the grass cap:
      with `shouldGenerateNoise()==true`, Paper runs vanilla noise *in addition* to the flat generator
      and the four flat layers only overwrote its floor. Fixed by returning `false` (disables vanilla
      noise); re-verified clean on the second run. (Skyblock hides the same effect because its island
      floats at y≈100.)
- [ ] **Not exercised (gate-7a limits, left unchecked deliberately):** the actual **gamemode + inventory
      swap on a real player join/world-change**, the **anti-dupe survival-restore on quit-in-creative**,
      the **menu-opener item give/right-click-open**, and **Bedrock Cumulus form rendering** all need a
      real client join (no client attaches to this headless stack). The pure logic behind them
      (profiles, gamemode parse, filtering, pagination, material/config parse) is unit-tested, but the
      live swaps and rendered surfaces are **gate-12 play-test obligations** for the team on
      `play.xpfarm.org`.

### Gate 7b — ecosystem matrix — NOT RUN
- [ ] Out-of-band; no updater manifest change in this branch. Not a release prerequisite.

### Gates 8–12 — release / updater / deploy / handoff — NOT PERFORMED (out of scope this run)
- [ ] Unpushed local branch. No tag, release, updater edit, or deployment. **Rollback:** the branch is
      isolated; `main` and M1's branch are untouched. `inventories.yml` is new machine-written state
      created on first player entry to creative; removing the plugin leaves worlds on disk (Paper owns
      them).

---

## Milestone 1 (`1.2.0`) — dev-cycle evidence (2026-08-29)

Built to the decided overhaul spec (`.scratch/worldcrud-overhaul/` issues #01, #02, #10; ADR 0001;
audits #03/#04) via the `/sdd opus` flow: 9 planned tasks, each an opus implementer + opus task
review, a final opus whole-branch review, and gate-7a runtime verification. Branch
`claude/practical-hugle-3756f1` off `main`; **not pushed, not tagged, not released** (release is out
of scope for this run). 13 commits, `f82477a..14ee1f8`.

**What M1 delivered:** persistent world registry (`worlds.yml`) managing all worlds with write-through
persistence, first-boot adoption, and synchronous startup auto-load reattaching skyblock generators —
fixing the headline bug (runtime-created worlds vanishing after restart); core-world guardrails;
loud rejection of unknown world types (canonical set NORMAL + SKYBLOCK_CLASSIC, absent → NORMAL);
permission subsystem cut (Bukkit `sender.hasPermission`, removing the non-Player security hole + leak
+ false-persistence bugs); sticky-logout rebuilt to persist full location write-through with a real
join restore; world-difficulty persisted; `playerdata list`/`player` fixed; and the #04 correctness
fixes (safe async folder delete, atomic-move rename+reload, non-lossy reset, `info` border threshold,
load records type, create rejects pre-existing folder, `getPluginMeta`, cleared static instance).

### Gate 4 — Compatibility — PASS
- [x] Java 25 / Paper 26.1.2 build 74 compile succeeds. `mvn clean verify` green.
- [x] `plugin.yml` `api-version` raised `'1.21'` → `'26.1'` (matches the compiled API; a compatibility
      change, re-verified at gates 6 and 7a — not a bare metadata edit). Version `1.2.0`.
- [x] Dependencies unchanged (paper-api `provided`, junit `test`); no new hard/soft depends. Permission
      management is deferred to Bukkit/LuckPerms (no `depend`/`softdepend` — checks use Bukkit nodes only).
- [x] Geyser/Floodgate/ViaVersion review: player-name resolution stays on `PlayerLookup` (Bedrock-safe);
      player data keyed by UUID; no chat-only flows added; all commands RCON/console-drivable. No Geyser
      API is called directly.

### Gate 5 — External services — N/A
- [x] None. No network/endpoint code added or present.

### Gate 6 — Tests and build — PASS
- [x] `mvn --batch-mode --no-transfer-progress clean verify` → **BUILD SUCCESS, 70 tests, 0
      failures/errors/skipped.** New pure-logic suites (TDD, red-first): `WorldTypesTest` (parse
      valid/invalid/absent), `WorldEntryTest` (serialization round-trip + bad-enum tolerance),
      `WorldRegistryTest` (save/load + core-name derivation via @TempDir), `WorldManagerTest` (border
      overflow + `isCustomBorder`), `LogoutLocationTest` (location round-trip + rename transform),
      `ParseDifficultyTest`, `WorldFoldersTest` (layout-aware resolver, both layouts + guard branches),
      and the pre-existing `PlayerLookupTest` + `PluginDescriptorTest`.
- [x] `PluginDescriptorTest` present and current; asserts `api-version == "26.1"`, the `worldcrud`
      command, and the `worldcrud.admin`/`worldcrud.teleport` nodes — parses the shipped YAML with the
      same SnakeYAML Paper uses.
- [x] Releasable JAR inspected: `target/worldcrud-1.2.0.jar` embeds `version: '1.2.0'`,
      `api-version: '26.1'`, main `org.xpfarm.worldcrud.WorldCRUDPlugin`; bytecode major 69 (Java 25).
      Shade is a no-op here (all deps provided/test); `original-*` excluded at the CI release step.

### Gate 7a — single-plugin runtime verification — PASS (with the limits below)
Two disposable Legendary stack runs via `scripts/test-stack.sh` (image
`05jchambers/legendary-minecraft-geyser-floodgate:latest`), the second on the final jar.

- [x] Paper, Geyser, Floodgate, ViaVersion start together. Paper reached `Done (14.1s)!`; Java port
      answered a real Minecraft handshake (`Paper 26.1.2 | protocol 775`, `0/20`). RCON `plugins`
      listed all four **green**: floodgate, Geyser-Spigot, ViaVersion, WorldCRUD `1.2.0`. Zero
      WorldCRUD exceptions/SEVERE across both boots.
- [x] **Headline fix verified — a runtime-created world survives a restart.** Created `testpersist`
      (NORMAL, border 500, difficulty HARD) and `sb1` (SKYBLOCK_CLASSIC), restarted the Paper container
      against the same volume: onEnable logged `World registry ready: 5 registered, 0 adopted, 2
      auto-loaded, 0 missing`; both worlds remained in `/worldcrud list` with `testpersist` border 500
      and `sb1` type SKYBLOCK_CLASSIC (generator reattached); `worlds.yml` persisted
      `border-radius: 500` + `difficulty: HARD` write-through.
- [x] Commands/guards exercised over RCON: create (NORMAL + SKYBLOCK_CLASSIC); unknown type `FLAT`/`VOID`
      rejected loudly with no world made; core guards refuse delete `world_nether`, rename
      `world_the_end`, reset `world` each with an explicit "Core world cannot be …" message; `info world`
      reports `World Border: None set` (border-threshold bug #5 fixed); `info <world>` shows the recorded
      type (not UNKNOWN). Config reload is per-plugin.
- [x] Ollama/Umami negative paths — N/A (no integrations).
- [ ] **Not exercised (gate-7a limits, left unchecked deliberately):** sticky-logout **join restore**
      needs a real player join (no client attaches to this headless stack) — the write-through store and
      pure restore logic are unit-tested, but the actual join teleport was not observed; and any
      Bedrock-client rendering. Both are gate-12 play-test obligations for the team on `play.xpfarm.org`.

### Gate 7b — ecosystem matrix — NOT RUN
- [ ] Out-of-band; no updater manifest change in this branch. Not a release prerequisite.

### Gate 8 — CI/CD — PASS
- [x] Standard plugin Actions workflow installed (`.github/workflows/build.yml`, triggers push→main + `v*`).
- [x] Successful main Actions run recorded before tagging. M1 fast-forwarded to `main`
      (`f82477a..4641ba3`) and pushed 2026-08-30; the `main` run for `4641ba3` completed
      `success` (run `33286831846`, 26s) **before** tag `v1.2.0` was created. No tag against a red/in-flight run.

### Gate 9 — Release `v1.2.0` — COMPLETE
- [x] Semantic version matches POM (`1.2.0`), embedded `plugin.yml`, and the `v1.2.0` tag.
- [x] Annotated tag `v1.2.0` on verified commit `4641ba3`, pushed; tag Actions run completed `success`
      (run `33286900001`, 19s). GitHub release published (`draft=false`, `prerelease=false`, by
      `github-actions[bot]`): https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.2.0
- [x] Exactly one updater-matching JAR (`worldcrud-1.2.0.jar`) + `SHA256SUMS.txt`; no `original-*` asset.
- [x] Downloaded assets pass `sha256sum --check` — `worldcrud-1.2.0.jar: OK`.

### Gates 10–12 — updater / deploy / handoff — NOT PERFORMED (out of scope this run)
- [ ] Updater manifest not edited (gate 10); no deployment (gate 11); handoff (gate 12) not run.
      **Rollback:** revert `main` to `f82477a` and delete tag/release `v1.2.0` if needed. `worlds.yml`
      is new machine-written state created on first enable; removing the plugin leaves worlds on disk
      (Paper still owns them).

---

The `1.1.2` sections below are historical (prior patch). This file did not exist before `1.1.2`.

## 1. Scope

- [x] Status is explicitly recorded as active, experimental, or excluded. `active`.
- [x] Purpose, commands, events, permissions, configuration, persistence, and acceptance checks are defined. Unchanged from the released plugin; see `README.md`. This patch adds no command, permission, config key, or persisted field.
- [x] Known limitations and any intentionally withheld gates are recorded. See below.

### What changes in 1.1.2

Six command call sites resolved a user-typed player name with `Bukkit.getPlayer(String)`.
Floodgate joins a Bedrock account under a prefixed Java-side username — `.acarm` for a player who
calls themselves `carm`, using Floodgate's default `username-prefix: "."`. `Bukkit.getPlayer`
matches a prefix of the *name*, so `getPlayer("carm")` cannot match `.acarm`: that name starts with
a dot, not a `c`. An operator naming the unprefixed form got "Player not found" for a player
standing in front of them.

All six now resolve through `PlayerLookup.resolveAllowingPartial`, which tries the typed name, then
the Floodgate-prefixed form, then a case-insensitive sweep (which also covers a server that
reconfigured the prefix), and only then Bukkit's partial matching — preserving the previous
partial-name behaviour rather than regressing it to exact-only.

Affected commands: `/worldcrud tp`, `difficulty`, `setpermission`, `removepermission`,
`listpermissions`, `playerdata player`.

Failed lookups now list who *is* online. Geyser bakes the command tree into one login packet and
never sends command-suggestion packets, so Bedrock players have no tab completion and no other
channel through which the correct prefixed name can reach them.

### Known limitations

- **No real Bedrock client was used.** The fix is verified by unit tests over the candidate-name
  logic and by a green build. Whether a live Floodgate join actually produces the `.`-prefixed name
  assumed here is **not** verified in this change.
- `PlayerLookup.resolve` and `resolveAllowingPartial` are **not** unit-tested: both call `Bukkit`
  statics, which need a running server, and this project has no MockBukkit dependency. Only the
  pure functions `targetNameCandidates` and `noSuchPlayerMessage` are covered.
- The Floodgate prefix is hardcoded to `.` rather than made configurable, deliberately — a plugin
  config key would be a second, unvalidatable source of truth for a value owned by Floodgate's
  config. A reconfigured prefix still resolves via the case-insensitive sweep.
- `PlayerLookup` is duplicated per plugin rather than shared, per the ecosystem design note.

## 2. Repository

- [x] Working tree was clean on `main` before this change; work is on branch `fix/floodgate-name-resolution`.
- [x] Existing user-owned worktree changes were identified and preserved. None existed.
- [ ] Remote, branch protection, and origin configuration verified. **Not performed** — out of scope for a local bug-fix branch; nothing was pushed, tagged, or merged.

## 3. Metadata

- [x] AGPL-3.0-or-later `LICENSE` and Maven license metadata are present and consistent. Both present from the released plugin.
- [x] `https://xpfarm.org` metadata is present in `pom.xml`.
- [x] Repository slug, artifact, releasable JAR, and `plugin.yml` names are consistent.
- [x] No secrets introduced by this change.

Gates 2 and 3 were satisfied by the existing released plugin; scaffold is not re-run.

**Note:** no source file in this repository carries a license header. `PlayerLookup.java` and
`PlayerLookupTest.java` were given one in the style used by the sibling `electric-furnace` repo, so
the two new files differ from their neighbours here. Backfilling headers across the existing
sources is a separate change and was not done.

## 4. Compatibility

- [x] Java 25 / Paper 26.1.2 build 74 compile succeeds. `mvn clean verify` green.
- [x] Hard dependencies, soft dependencies, and load ordering reviewed. Unchanged; none added. `PlayerLookup` uses only Bukkit API and does **not** link against the Floodgate API, so no `softdepend` is required.
- [x] Geyser/Floodgate/ViaVersion review covers Bedrock-safe input and identity behavior. This change *is* that review's outcome for player-name input: it is the Bedrock identity fix.

## 5. External services

- [x] External integrations are disabled by default or require explicit configuration. Not applicable — none.
- [x] Ollama/Umami-style endpoints optional and failure-tolerant. Not applicable.
- [x] Endpoint failure cannot fail startup. Not applicable.

## 6. Tests and build

- [x] Unit tests cover separable logic and failure paths where applicable. 8 tests added in `PlayerLookupTest` covering candidate ordering, the already-prefixed case, trimming, null/blank, and both failure-message forms. Written failing first: with the helper absent the build failed to compile with `cannot find symbol: variable PlayerLookup` at 11 sites.
- [x] `mvn --batch-mode --no-transfer-progress clean verify` succeeds. `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0` / `BUILD SUCCESS`. Both `PlayerLookupTest` (8) and the pre-existing `WorldTypesTest` (2) confirmed executing in `target/surefire-reports/`.
- [x] The releasable JAR and embedded `plugin.yml` were inspected; `original-*` JARs are excluded. Verified by unzipping the built JAR. Embedded `plugin.yml` reads `version: '1.1.2'`, `api-version: '1.21'`, `main: org.xpfarm.worldcrud.WorldCRUDPlugin`. Bytecode major version of the first `.class` entry is **69 (Java 25)**, matching the ecosystem standard.

      **Exclusion is at the CI release-asset step, not at build time.** `target/` contains both
      `worldcrud-1.1.2.jar` and `original-worldcrud-1.1.2.jar` — the `original-*` JAR *is* still
      produced locally. It is excluded from released assets by `.github/workflows/build.yml`, which
      filters `! -name 'original-*'` on both the SHA256SUMS step and the `gh release upload` step
      (and excludes `!target/original-*.jar` from the uploaded build artifact). So no `original-*`
      JAR can reach a release, but one does exist on disk after a local build.

      `maven-shade-plugin` is a **no-op** here: every dependency is `provided`/`test` scope, so it
      shades nothing and exists only to rename the untouched jar, which is what creates the
      `original-*` file. `agua-de-florida` resolved this by removing shading entirely; doing the
      same here is out of scope for this change.

**Surefire:** no `maven-surefire-plugin` declaration was needed. Maven 3.9.16's default surefire
(3.5.4) auto-detects `JUnitPlatformProvider` and runs Jupiter tests here; this was verified by name
in the build output and in `target/surefire-reports/`, not assumed. Adding the `3.5.2` pin used by
`electric-furnace` would have been a downgrade, so the pom's build section is unchanged.

## 7. Matrix

### 7a — single-plugin runtime verification (`1.1.2`) — PARTIAL

Evidence below comes from a **single disposable Legendary stack run on 2026-07-20**
(image `05jchambers/legendary-minecraft-geyser-floodgate:latest`) with **all six fixed plugin
JARs mounted together**. The same run backs the gate 7a note in all six repositories.

- [x] Paper, Geyser, Floodgate, and ViaVersion start successfully together. **Verified.** Paper
      reached `Done (18.178s)! For help, type "help"`. The Java port answered a real Minecraft
      protocol handshake — not merely a TCP connect — reporting `Paper 26.1.2 | protocol 775` and
      `PLAYERS: 0 / 20`. `/plugins` reported 9 plugins, all green/enabled: AguaDeFlorida, floodgate,
      Geyser-Spigot, GlutenFreeBread, StarterPack, TheCurse, ViaVersion, WildWeatherUpdate,
      WorldCRUD. Companion versions observed: floodgate v2.2.5-SNAPSHOT (b138-fc99cfc),
      Geyser-Spigot v2.11.0-SNAPSHOT (Geyser 2.11.0-b1200), ViaVersion present; Geyser started on
      UDP port 19200. Each plugin enabled at its new version with **zero exceptions, errors, or
      SEVERE lines attributable to any of the six** — including `Enabling WorldCRUD v1.1.2`.
- [ ] Java and Bedrock smoke tests cover joins plus affected commands, events, permissions,
      persistence, and reloads. **PARTIAL — the Java side was exercised, the Bedrock side was not.
      Left unchecked deliberately.**

      *What was exercised.* The **Floodgate prefix assumption was confirmed empirically, not merely
      from documentation**: reading `/minecraft/plugins/floodgate/config.yml` inside the running
      container on the Floodgate 2.2.5 build showed `username-prefix: "."` and
      `replace-spaces: true`, alongside the shipped comment "Floodgate prepends a prefix to bedrock
      usernames to avoid conflicts". The `.` prefix this fix depends on is now **observed on the
      actual runtime, not assumed** — the single most important upgrade to the evidence.

      The **new failure path was then exercised end-to-end over RCON on the live server** for every
      fixed command across all six plugins — `/aguadeflorida give carm`, `/curse start carm`,
      `/curse book carm`, `/worldcrud listpermissions carm`, `/starterpack give carm`,
      `/gfbread clear carm`, and `/weather trigger rain carm` — and each returned the new
      message with no exception: exactly `No player matches 'carm'; no players are online.` This proves that
      `PlayerLookup.resolve` / `resolveAllowingPartial` / `onlineNames` / `noSuchPlayerMessage`
      actually execute correctly against real Bukkit APIs, that command dispatch reaches them, and
      that the message renders — none of which the unit tests could show.

      *What remains unverified.* **The positive match is still unproven.** No real Bedrock client
      was available, so no player with a `.`-prefixed Java-side username ever joined. What is
      verified is that the resolution path runs without error and that the not-found branch is
      correct; that `/worldcrud listpermissions carm` actually **finds** a Bedrock player named `.acarm` has
      **not** been observed. Only the empty-online-list branch of `noSuchPlayerMessage` was
      exercised; the branch that lists online player names was not. The operator will verify live on
      the dev server with helpers. `resolve` / `resolveAllowingPartial` still have **no unit-test
      coverage** (Bukkit statics, no MockBukkit).
- [ ] Public deployment smoke tests verify `play.xpfarm.org` reaches the intended Java and Bedrock entry points. Belongs to gate 11, not this gate.
- [x] Ollama and Umami unavailable-endpoint tests keep the server and plugins available when applicable. Not applicable — no external integrations.

### 7b — ten-plugin ecosystem matrix — NOT RUN

- [ ] Fresh-volume Legendary stack test covers all ten updater-managed plugins.
- [ ] Per-plugin manifest state recorded.

Out-of-band and not a prerequisite for this patch: no updater manifest entry and no dependency changes.

### 7b — ecosystem matrix (12 plugins) — PASSED 2026-07-21

Trigger: the updater manifest changed — Timber Blast `v1.0.0` was enrolled
(`carmelosantana/minecraft-plugin-updater` commit `6065b03`), taking the roster from 11 to 12.

- [x] Fresh-volume Legendary stack test covers all updater-managed plugins. **12/12 PRESENT.**
      Run via the shared rig (`xpfarm-test-stack matrix up --from-releases`) on a fresh volume,
      roster read from the live `plugins.json` rather than a hardcoded list. The rig cross-checks
      the plugin count the server announces against what it parsed, and asserts each plugin is
      **enabled**, not merely listed.
- [x] Each updater-managed plugin's manifest `enabled` value, default state, and expected
      fresh-volume behavior are recorded separately. All 12 entries have `enabled` absent
      (equivalent to `true`) and no `pin`; every one was therefore expected to install and enable,
      and every one did. No entry was disabled, so there is no intentional-absence row this run.
- [x] Paper, Geyser, Floodgate, and ViaVersion start successfully together.
      Paper reached `Done (15.543s)! For help, type "help"`; the Java port answered a real
      protocol handshake reporting `Paper 26.1.2 | protocol 775`, `PLAYERS: 0 / 20`. Companions:
      Geyser-Spigot 2.11.0-SNAPSHOT, floodgate 2.2.5-SNAPSHOT, ViaVersion 5.11.0.
- [ ] Java and Bedrock smoke tests cover joins. **Not performed — no client attaches to this
      stack by design.** Per `PLUGIN_LIFECYCLE.md` §7 this is not a blocker; client behavior is a
      tracked gate-12 play-test obligation, not a matrix result.
- [x] `play.xpfarm.org` reaches the intended Java and Bedrock entry points.
      Read-only production check, separate from the disposable stack: DNS `168.231.74.113`;
      Java `25565` answered a real handshake (`Paper 26.1.2 | protocol 775`, 1 player online);
      Bedrock UDP `19132` reachable.
- [x] Ollama and Umami unavailable-endpoint tests keep the server and plugins available.
      Neither service exists in this stack, so this is the negative path by construction. Both
      self-disabled cleanly: `Ollama integration is disabled; no API client or listeners were
      started.` and `Umami analytics is disabled; no tracking listeners or network clients were
      started.` Server stayed healthy (`list` responded) with all 12 enabled.

This plugin's row: the updater reported `WorldCRUD: installed v1.1.2` from the published release
asset and Paper enabled it alongside the other 11. `--from-releases` was used deliberately — it
installs the real published assets through the real updater, so this is what production installs.

Co-resident: AguaDeFlorida 2.0.0, CopperKingdom 0.2.1, TheCurse 0.2.2, DeathDepot 1.1.1, ElectricFurnace 0.2.1, GlutenFreeBread 1.1.3, Ollama 0.2.1, StarterPack 1.1.2, TimberBlast 1.0.0, Umami 1.1.1, WildWeatherUpdate 1.0.2.

Zero exceptions, SEVERE lines, or enable failures attributable to any plugin. No secrets in any
log line. Stack torn down with `matrix down`; lease released, no orphaned containers.

## 8. CI/CD

- [x] Standard plugin Actions workflow is installed. Present in `.github/` from prior releases.
- [x] Successful main Actions run is recorded before tagging. `fix/floodgate-name-resolution` was merged fast-forward to `main` and pushed on 2026-07-20. The `main`-branch Actions run for commit `a14832c` completed with conclusion `success` **before** tag `v1.1.2` was created. No tag was pushed against a red or in-flight run.
- [ ] Workflow permissions reviewed against the documented contract. Not re-reviewed in this change.

## 9. Release — `v1.1.2` COMPLETE

- [x] Semantic version matches the POM, plugin metadata, and `v<version>` tag. Verified: `pom.xml` `<version>` `1.1.2` equals tag `v1.1.2` equals the `plugin.yml` version read out of the built JAR.
- [x] Successful tag Actions run and GitHub release recorded. Annotated tag `v1.1.2` created on verified commit `a14832c` and pushed; the tag Actions run completed with conclusion `success`. GitHub release published 2026-07-20 14:47:52 UTC with `draft=false`, `prerelease=false`, and it is now the repository's Latest release.
- [x] Release contains exactly one updater-matching JAR plus `SHA256SUMS.txt`. Verified by downloading the published release assets: exactly one JAR matching the updater asset pattern, plus `SHA256SUMS.txt`, and no `original-*` JAR.
- [x] Downloaded release assets pass `sha256sum --check`. Reported `OK` for the JAR.

## 10. Updater

- [ ] Updater manifest covers repository, destination, asset regex, legacy globs, enabled state, pin. **Not verified** in this change; no manifest edit was made or needed for a patch release.
- [ ] Fresh install, upgrade, no-op, archival, and failure behaviors pass. Not run.
- [ ] Updater dry-run uses a disposable directory. Not run.
- [ ] Failure retains the installed JAR and fail-open behavior. Not run.

Updater enrollment work was **not performed in this pass** (`v1.1.2` release only).

## 11. Deployment

- [ ] Dokploy redeployment notes identify the full recreation used to rerun the one-shot updater. Not performed.
- [ ] Updater completion, Minecraft startup, destination JAR, and logs inspected. Not performed.
- [ ] No production plugin hot reload was used. No deployment occurred.

**Not performed.** The operator will deploy and verify live on `play.xpfarm.org` via the dev server with helpers.

**Rollback:** this patch changes only name resolution at six command call sites and adds one new
class. Reverting the commit restores `1.1.1` behaviour exactly; there is no migration, no persisted
state change, and no config change.

## 12. Handoff

- [ ] Current-state documentation refreshed with release, CI, updater, and deployment state. Not performed — the work is an unpushed local branch.
- [x] Known limitations and skipped checks are recorded. See §1 and the unchecked boxes above.
- [x] Evidence distinguishes what was verified from what was not. The build and unit-test results are real and reproducible; every runtime, release, updater, and deployment gate is explicitly unchecked.

## Release log — v1.6.0 (2026-12-13, Paper 26.3 security and CPU pass)

- **Scope.** Retarget to Paper 26.3 (paper-api `26.3.build.273-stable`, `api-version: '26.3'`;
  26.1.2 unsupported since 2026-07-26), fixes from the Codex Sol 5.6 / Daybreak Blue security
  review (see this repo's commit log), and workflow actions pinned to commit SHAs.
- **Gate 6.** `mvn clean verify` on Java 25.0.3: Tests run: 227, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS.
- **Gate 7a/7b.** Full-roster `xpfarm-test-stack matrix up --from-local` on Paper 26.3
  (protocol 777): 23/23 PRESENT, no plugin errors in the boot log. Idle and synthetic-load
  JFR profiles via `tools/xpfarm-cpu-profile`; tick time 0.1 ms. No client join was performed.
- **Gate 8b/9.** Main run `49171248321` completed/success; tag run
  `49171649148` completed/success; assets are exactly one JAR plus `SHA256SUMS.txt`, no
  `original-*`; `sha256sum --check`: `worldcrud-1.6.0.jar: OK`.
- **Published as a prerelease on purpose.** Production reported Paper 26.2 on 2026-12-13, and a
  26.3 `api-version` will not load there. The updater follows the latest *stable* release, so
  production keeps the previous version until the operator moves the server to 26.3 and the
  release is flipped with `gh release edit v1.6.0 --prerelease=false --latest`.
