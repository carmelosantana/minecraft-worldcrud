<!-- wayfinder:map -->
# WorldCRUD Overhaul — Wayfinding Map

## Destination

A **decided plan** for modernising and extending WorldCRUD, split into **four milestones**, each
handed off as its own `/sdd opus` chip (implementer + reviewer). This map resolves the open
*decisions* for each milestone; it does **not** write plugin code (see Notes → "Plan, don't do").
The way is clear when every decision ticket below is resolved and each milestone has a spec sharp
enough for an `/sdd` session to build without further design.

The milestones (each = one `/sdd` chip). **M3 (Buildpaste) was dropped — see Out of scope.** Three
active milestones remain:

- **M1 — World persistence & deep-dive cleanup.** ✅ **BUILT 2026-08-29** (branch
  `claude/practical-hugle-3756f1`, unpushed; not released). Fix bug #1 (runtime-created worlds vanish
  after restart) via a persistent world registry + startup auto-load; full audit & reconcile of drift
  and the undocumented subsystems. Delivered via `/sdd opus` (9 tasks, per-task + whole-branch opus
  review) and runtime-verified on a disposable Legendary stack — a created world survives a restart.
  Gate-7a runtime surfaced (and fixed) a Paper 26.1 dimension-layout gotcha: worlds live under
  `<container>/<primary>/dimensions/minecraft/<name>`, not `<container>/<name>`, so folder-existence
  checks needed a layout-aware resolver. Evidence: `docs/PLUGIN_CHECKLIST.md` § Milestone 1. Release
  (gates 8–12) deferred — out of scope for the build run.
- **M2 — Reconnect feature.** ✅ **BUILT 2026-08-29** (branch `claude/festive-kepler-d07111` off M1's
  branch, unpushed; not released). Manual `/worldcrud reconnect` reconciles the registry against disk —
  adopt orphaned folders, correct type/generator (admin arg + marker file written on create), surface
  missing worlds — plus `/worldcrud forget <name>`. Non-destructive + report-first; detection reuses
  M1's layout-aware resolver (verified on the Paper dimension layout at gate 7a). Delivered via
  `/sdd opus` (opus implementer + adversarial opus review, all findings addressed) and runtime-verified
  on a disposable Legendary stack (orphan copied in → adopted with marker-detected type; ghost entry →
  surfaced missing → `forget` removed it; core guard refused). Evidence:
  `docs/PLUGIN_CHECKLIST.md` § Milestone 2. Release (gates 7b–12) deferred — out of scope for the run.
- **M4 — Creative world + native world-jump menu.** ✅ **BUILT 2026-08-29** (branch
  `claude/worldcrud-m4-creative-menu` off M1's branch, unpushed; not released). A shared superflat
  (FLAT) creative world — auto-created + registered, forces CREATIVE with a separate creative
  inventory (anti-dupe `WorldInventoryService`), calm builder env, sticky-logout opt-out — plus a
  build-fresh Bedrock-first native menu (Cumulus form + Java chest fallback, own code; Floodgate/
  Cumulus soft deps), a compass menu-opener item on join, and `/worldcrud menu`. Delivered via
  `/sdd opus` (opus implementer + opus reviewer), TDD (90 tests) and gate-7a runtime-verified on a
  disposable Legendary stack: the creative world exists as a genuine superflat (bedrock/dirt/dirt/
  grass + air), survives a restart, unknown-type rejection now lists FLAT. Gate-7a caught and fixed a
  real generation bug (vanilla noise ran under the flat generator, leaving stone above the grass).
  Version 1.2.0 → 1.3.0. Evidence: `docs/PLUGIN_CHECKLIST.md` § Milestone 4. Release (gates 8–12)
  deferred. Client-visible behaviour (the actual gamemode/inventory swap on a real join, Bedrock form
  rendering) is a gate-12 play-test obligation (no client attaches to the headless stack).

## Notes

**Domain.** xpfarm.org Minecraft Paper plugin. Java 25, Paper API `26.1.2`, `api-version 26.1`.
Runs behind **Geyser + Floodgate** — Bedrock players are first-class; menus must be Bedrock-first
(Cumulus forms) with a Java chest fallback, mirroring the sibling plugin `xpfarm-pizza`
(`~/Projects/Minecraft/Plugins/xpfarm-pizza`). Coordinates `org.xpfarm:worldcrud:1.1.2`, AGPL-3.0.

**Plan, don't do.** This effort is planning only. Tickets resolve *decisions*; implementation
happens later in `/sdd opus` chips, one per milestone. Do not modify `src/` while working this map.
(Research tickets that only *read* code/docs are the exception and may run AFK.)

**Skills every session should consult.** `minecraft-plugin-dev` and the
`minecraft-plugin-ecosystem` suite (Geyser/Floodgate safety, the external-service contract, Maven
verify, gate discipline). For decision tickets: `mattpocock-skills:grilling` +
`mattpocock-skills:domain-modeling`. For UI/behaviour questions: `mattpocock-skills:prototype`.

**Cross-plugin fact.** `xpfarm-pizza` already drives WorldCRUD via command dispatch
(`worldcrud teleport %world%`, run-as player-elevated). Pizza exposes **no API/ServicesManager** —
integration is command dispatch + `config.yml` edits only. WorldCRUD has **no GUI code** today.

**Milestone → chip handoff.** Each milestone's resolved tickets are the spec for its `/sdd` chip.
Milestones are ordered by dependency (M1 is the foundation); a later milestone's chip should not
start before its blocking decisions are resolved.

## Decisions so far

<!-- the index: one line per closed ticket, gist + link; detail lives in the ticket -->

- [Hidden-subsystem audit](issues/03-hidden-subsystem-audit.md): sticky-logout's join teleport is
  dead code + drops position; PlayerData persists only on clean shutdown (crash-lossy, unbounded);
  the "permission system" is ephemeral/leaky Bukkit attachments; "per-player difficulty" is really
  per-world; skyblock works but `config.yml allowed-types` is read by no code; `playerdata` is
  online/count-only.
- [Buildpaste legality](issues/06-buildpaste-legality.md): BuildPaste **does** have Terms (German
  law, all IP reserved) that prohibit scraping + security circumvention; official plugin is closed
  ARR; no public API. Coexist/defer = LOW risk; direct endpoints = MED–HIGH. Go/no-go graduated to
  [#09](issues/09-buildpaste-go-no-go.md).
- [World registry & startup auto-load](issues/01-world-registry-startup-autoload.md): persistent
  `worlds.yml` registry manages **all** worlds (incl. core, with delete/unload guardrails); first
  boot adopts all on-disk folders; synchronous auto-load in `onEnable` (skip already-loaded, missing
  → Reconnect); **write-through** persistence. Fields: name/type/environment/generator/border/spawn/
  auto-load. → [ADR 0001](../../docs/adr/0001-world-registry.md). **Unblocks #05, #08.**
- [World types & config drift](issues/02-world-types-and-config-drift.md): canonical set = `NORMAL` +
  `SKYBLOCK_CLASSIC` only (skyblock kept as a public type; FLAT/ISLAND/VOID purged); unknown type →
  reject loudly on create (default only for absent arg); `config.yml allowed-types` removed (enum is
  source of truth); README/CHANGELOG reconciled. Pre-settles skyblock-keep for #10.
- [Deep-dive bug sweep](issues/04-deep-dive-bug-sweep.md): 15+ correctness bugs — HIGH: folder-delete
  ignores results (corrupt worlds), `renameWorld` never reloads, `resetWorld` data loss, heavy ops on
  main thread; MED: bogus border in `info`, non-Player admin security hole, type not recorded on
  load. Geyser `.`-prefix fix confirmed complete. Disposition graduated to
  [#10](issues/10-m1-scope-and-subsystem-disposition.md).
- [M1 scope & subsystem disposition](issues/10-m1-scope-and-subsystem-disposition.md): sticky-logout
  **keep & fix** (full location + real restore + safe flush); permission subsystem **cut → LuckPerms**
  (removes 3 bugs incl. the security hole); difficulty **redocumented as world difficulty**; playerdata
  **fixed minimally**; `resetWorld` **redesigned non-lossy in M1** (registry-backed); deep async/perf
  **deferred** to a future fix ticket; docs reconciled. **→ M1 spec is complete.**
- [Reconnect UX & orphan detection](issues/05-reconnect-ux-orphan-detection.md): manual "reconcile
  registry ↔ disk" — adopt orphaned folders, correct type/generator (admin arg + a marker file
  WorldCRUD writes into worlds it creates), surface missing worlds. `level.dat`-based detection (dims
  grouped, **via M1's layout-aware resolver** — Paper 26.1 puts worlds at
  `<container>/<primary>/dimensions/minecraft/<name>`, not top level); non-destructive + report-first;
  missing kept flagged, `forget` removes them. **→ M2 spec complete; BUILT 2026-08-29** (branch
  `claude/festive-kepler-d07111` off M1's branch, unpushed).
- [Creative world](issues/07-creative-world.md): one shared **superflat (FLAT)** creative world (adds
  a real FLAT type to the enum); auto-created + registered; force CREATIVE on entry / restore prior
  gamemode on exit; **separate creative inventory** (anti-dupe, new per-world-inventory subsystem);
  calm builder defaults (no mobs/PvP/explosions, always day); opts out of sticky-logout. **Unblocks
  #08.** M4 builds on M1 code — spin its chip off M1's branch / merged `main`.
- [Native world-jump menu](issues/08-native-menu-design.md): **build-fresh Bedrock-first** menu
  (Cumulus form + Java chest fallback, own code); content = accessible managed worlds (dims excluded,
  permission-filtered, per-world icon/visibility); entry = join **item** (compass) + `/worldcrud menu`
  for pizza; **direct in-process** teleport applying #07's creative swap; coexists with pizza's world
  buttons. Includes chest + form layout sketches. **→ M4 spec complete.**

## Not yet specified

Fog toward the destination — in scope, not yet sharp enough to ticket. Graduates as the frontier
advances (esp. once the two research tickets #03/#04 and the buildpaste legality ticket #06 land).

**M1:** both audits landed. Disposition (keep/cut/document/fix + bug scope + doc reconciliation) is
now the decision ticket [#10](issues/10-m1-scope-and-subsystem-disposition.md). No M1 fog remains
beyond what #01, #02, #10 resolve.

**M4:** both decisions resolved (#07 creative world, #08 native menu). Spec complete. No fog remains.

---

**🏁 Map fully charted (2026-08-29).** Every decision ticket is resolved; M3 ruled out of scope.

**🔗 Integrated (2026-08-30).** All three built milestones were merged into one coherent release and
runtime-verified together. Milestone status: **M1 built** (v1.2.0, shipped via origin tag) · **M2 built**
· **M4 built** → **all three integrated into `1.3.0`** on branch `claude/awesome-proskuriakova-0690aa`
(off `main`; merge order M1→M2→M4). One semantic merge break (M2's `WorldManager.generatorFor` referenced
the `SKYBLOCK_GENERATOR` constant M4 deleted when it centralized generator ids into `WorldGenerators`;
fixed by delegating to `WorldGenerators.idFor`, which also covers FLAT). Version reconciled to `1.3.0`
(M1's `1.2.0` already shipped, so the combined M2+M4 release is `≥ 1.3.0`; both siblings' own target);
`pom.xml` / README / CHANGELOG agree; the CHANGELOG has one unified `[1.3.0]` over M2+M4 above the shipped
`[1.2.0]`. **Combined `mvn verify` = 100 tests / 0 failures** across all three milestones; **gate-7a runtime
PASS** on a disposable Legendary stack — the registry+resolver (M1), reconnect/forget+missing-detection
(M2), and the superflat creative world + FLAT type + player-only menu (M4) all coexist, with a created
world surviving a restart and zero WorldCRUD SEVERE. Evidence: `docs/PLUGIN_CHECKLIST.md` §
"Integrated release (`1.3.0`)".

**🚢 Shipped (2026-08-30).** Operator-approved release: `main` fast-forwarded to the integration head,
main CI green (run `33313808798`) before tagging, annotated tag **`v1.3.0`** on `788e3d6`, tag run
`33313850865` green, GitHub **release `v1.3.0`** published (one `worldcrud-1.3.0.jar` + `SHA256SUMS.txt`,
`sha256sum --check` OK): https://github.com/carmelosantana/minecraft-worldcrud/releases/tag/v1.3.0 .
Updater entry already enrolled (unpinned → resolves `v1.3.0`; dry-run/install/no-op/legacy-archival
verified in a sandbox), so **enrolled & ready for pickup** (deployment = updater pickup on the server's
next recreation, outside this toolkit; not confirmed). Gate 12 handoff recorded in the plugin checklist;
the shared `CURRENT_STATE.md` handbook commit is **blocked** pending human reconciliation of another
session's concurrent uncommitted rows (Flashlight / TNT Library / Tuesday Twister). Client-render surfaces
(live gamemode/inventory swap, Bedrock Cumulus form) remain a `play.xpfarm.org` play-test obligation.

## Out of scope

Work consciously ruled beyond this effort's destination. Never graduates; returns only as a fresh
effort if the destination is redrawn.

- **M3 — Buildpaste support (dropped 2026-08-29).** Ruled out of scope by
  [#09](issues/09-buildpaste-go-no-go.md): BuildPaste's Terms prohibit scraping (German law, IP
  reserved), the official plugin is closed/ARR, and there's no public API — not worth supporting, and
  permission outreach not pursued. The legality research
  [#06](issues/06-buildpaste-legality.md) stays on file. Returns only as a fresh effort if revisited.
