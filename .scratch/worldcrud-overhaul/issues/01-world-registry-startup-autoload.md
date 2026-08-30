# World registry & startup auto-load design

Milestone: M1 — World persistence & deep-dive cleanup
Type: grilling
Status: resolved
Blocked by: —

## Question

Runtime-created worlds vanish after a server restart (bug #1). Root cause is confirmed:
`WorldManager` holds `managedWorlds` (a `HashSet`) and `worldTypeMap` (a `HashMap`) **in memory
only**, with no disk persistence. On `onEnable`, `loadExistingWorlds()` iterates
`Bukkit.getWorlds()` — which contains only the worlds Paper auto-loads at boot (the main world).
Folders for runtime-created worlds exist on disk, but nothing re-loads them, so they disappear from
`/worldcrud list` and teleport until an admin "recreates" the world (which reloads the folder).

Decide the **world registry**: the persistent source of truth that makes worlds survive restarts.

- **What is persisted per world?** At minimum the world name and `WorldTypes`. Also border
  radius? Spawn location/override? Environment? Generator id (for skyblock)? Difficulty (there is a
  per-world/per-player difficulty subsystem — see #03)?
- **Where does it live?** A dedicated `worlds.yml` / JSON data file under the plugin data folder, a
  section inside `config.yml`, or Bukkit's `WorldCreator` + a manifest? (Note: `config.yml` already
  carries a `sticky-logout.worlds` map — relationship to decide.)
- **Load timing & ordering on startup.** Load all registered worlds in `onEnable`? Synchronous vs.
  scheduled? Interaction with skyblock generators that need a custom generator at load time (a world
  loaded without its generator loads wrong). How to fail gracefully if a folder is missing (→ this
  is the seam into M2 Reconnect, #05).
- **Registry mutation points.** create / delete / rename / reset must keep the registry in sync
  (today `renameWorld` moves the folder but nothing persists the new name across restart).
- **Migration.** Worlds already on disk from before this change — adopt them into the registry on
  first boot, or require a reconnect (#05)?

This decision is the foundation for M1 and **blocks** M2 (#05) and M4's menu (#08), which both need a
reliable, restart-surviving world list.

## Answer

Resolved via grilling (3 rounds). See also [ADR 0001](../../../docs/adr/0001-world-registry.md) and
[CONTEXT.md](../../../CONTEXT.md) for the vocabulary.

**The world registry.** A persistent registry becomes the source of truth for worlds; it survives
restarts and drives auto-load.

- **Scope — manage *all* worlds.** The registry tracks **every** world, including the vanilla main
  world and its nether/end. "Managed world" therefore means every world. (User reversed the initial
  "only plugin-made" scope in favour of one unified list — accepted, with core-world guardrails
  below.)
- **Storage:** a dedicated **`worlds.yml`** in the plugin data folder (machine-written, kept out of
  the human-edited `config.yml`).
- **Fields per world:** `name`, world `type` (`WorldTypes`), `environment`, `generator id` (so
  `SKYBLOCK_CLASSIC` reloads with its generator), `border radius`, `spawn override`, and an
  `auto-load` flag.
- **First-boot adoption / migration:** scan the world container and **adopt every on-disk world
  folder** into the registry (including core worlds), so existing worlds from the old in-memory code
  survive restart transparently (fixes bug #1 for them). Adopted worlds default to `NORMAL` with no
  generator; type/generator correction for skyblock is Reconnect's job (#05). Border/spawn/environment
  are read live from the loaded world and persisted.
- **Startup load:** load registered auto-load worlds **synchronously in `onEnable`**, reattaching the
  skyblock generator from the persisted generator id. **Skip worlds Bukkit already loaded** (the core
  worlds are loaded before `onEnable` — never double-load). A registered world whose **folder is
  missing** is flagged `missing`, logged, and left for Reconnect (#05); enable never crashes.
- **Write durability:** **write-through** — persist `worlds.yml` immediately on every mutation
  (create / delete / rename / reset / border / setspawn / auto-load toggle), plus a safety save on
  disable. (Deliberately avoids the on-disable-only crash-loss pattern the audit found in
  PlayerDataManager, #03.)
- **Core-world guardrails:** the main world + its nether/end are **registered and border/spawn-
  manageable, but `delete` / `unload` / `rename` / `reset` are refused** with a clear message (Bukkit
  forbids unloading the default world anyway; deleting it bricks the server). Core worlds are
  force-`auto-load` and cannot be marked dormant.
- **Auto-load flag semantics:** default **on** for every registered world; a non-core world may be
  marked "no auto-load" (registered but dormant, loaded on demand / via #05). Core worlds are always
  on.

**Unblocks:** M2 Reconnect (#05) and M4 native menu (#08, still also needs #07). The "missing folder"
flag is the explicit seam into #05.
