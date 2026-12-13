# Changelog

All notable changes to WorldCRUD are documented here.

## [1.6.0] - 2026-12-13

- Requires a Paper 26.3 server: built against paper-api 26.3, api-version '26.3'.

### Security

- World names are validated centrally. New names (`create`, `rename` target) must match
  `[A-Za-z0-9_-]{1,64}` and not be a reserved name; a name such as `../something` is refused with a
  clear message. Every folder move, load and recursive delete now checks that the folder's real
  (symlink-resolved) path sits inside the server world container, and the check runs before the
  world is unloaded, so a refused operation leaves the world online. Existing worlds with other
  names keep working.
- Creative/survival inventory swaps are transactional. The incoming profile is decoded and
  validated first, then the outgoing profile and the active-profile marker are written in one
  atomic save (temp file, fsync, atomic move); the live inventory changes only after that save
  succeeds. A failed save or a corrupt profile leaves the player's inventory untouched and moves
  them back to the world their inventory belongs to, instead of clearing items. A corrupt
  `inventories.yml` is quarantined to `inventories.yml.corrupt-<timestamp>` rather than silently
  replaced, and a corrupt single profile is copied aside the same way.
- The menu-opener item and `MenuService.open` recheck `worldcrud.menu` on every use.

### Changed

- Joining in survival no longer rewrites `inventories.yml`.

## 1.3.2 - 2026-08-30

### Changed

- Advancements can no longer be farmed in a creative-managed world. When a player completes an
  advancement while inside a world WorldCRUD manages as creative (currently the shared creative
  world), it is immediately revoked back to incomplete — **except recipe advancements** (keys under
  `recipes/`), which are kept so the recipe book keeps working. Survival and other non-creative
  worlds are untouched, and already-earned advancements are never stripped (prevent-new only).
  Enforced in the new `CreativeAdvancementListener`, keyed on `CreativeWorldService` so it will also
  cover future creative-managed worlds.

## 1.3.1 - 2026-08-30

### Fixed

- Creative-world players falling into the void (past the superflat floor, which creative players
  can break) no longer die. Two new `creative-world` config options, both default **on** and
  applying to any creative-managed world: `void-protection` rescues a player who drops below the
  world floor by teleporting them back to the creative world's spawn and cancels the VOID damage
  that would otherwise kill them even in creative; `protect-floor` stops players from breaking the
  bedrock floor in the first place. Enforced in `CreativeWorldListener`.

## 1.3.0 - 2026-08-30

Two milestones integrated on top of the Milestone 1 registry (1.2.0): **Milestone 2** —
reconnect/forget to reconcile the registry against disk — and **Milestone 4** — a shared
creative world and a native, Bedrock-first world-jump menu.

### Added

Reconnect & registry reconciliation (Milestone 2)

- `/worldcrud reconnect` reconciles the registry with disk and applies three jobs:
  **adopt** orphaned world folders (present on disk, absent from the registry), **correct** an
  adopted world's type/generator (e.g. a skyblock world stuck as `NORMAL` so it loads without its
  generator), and **surface** missing worlds (registered but the folder is gone). It prints a report
  first, then applies. Non-destructive — it only loads and registers, never deletes or moves files.
- `/worldcrud reconnect <name> [type]` reconnects a single world; an optional type overrides
  detection.
- `/worldcrud forget <name>` removes a missing world from the registry. Missing entries are never
  auto-purged (the folder may return), so removal is always a deliberate `forget`.
- WorldCRUD now writes a small marker file (type + generator id) into every world folder it creates,
  so reconnect auto-detects the correct type for plugin-made worlds. Orphans without a marker
  (external copies, or worlds created before this) fall back to the admin-supplied type.
- Orphan detection uses `level.dat` and the layout-aware resolver (classic and Paper dimension
  layouts) and groups `<name>_nether` / `<name>_the_end` with their base world rather than adopting
  them as separate managed worlds.
- Tab-completion for `reconnect` lists orphaned + missing world names (and a type override); `forget`
  lists missing world names.

Shared creative world & native menu (Milestone 4)

- **Creative world.** A single shared superflat (`FLAT`) creative world, auto-created and
  registered on first enable so it persists and auto-loads. Entering it forces CREATIVE and swaps
  to a separate creative inventory; leaving restores the player's prior gamemode and survival
  inventory (stored write-through in `inventories.yml`), so creative-spawned items never leak into
  survival. Calm builder defaults: peaceful, no PvP, no explosions or fire spread, always day and
  clear weather. It opts out of sticky-logout.
- **Real `FLAT` world type.** A genuine superflat generator (bedrock/dirt/dirt/grass on every
  chunk), restoring the `FLAT` type Milestone 1 removed as a fake silent-fallback. Canonical type
  set is now `NORMAL`, `SKYBLOCK_CLASSIC`, `FLAT`.
- **Native world-jump menu.** A Bedrock-first menu — a Cumulus form for Bedrock/Geyser players, a
  paged Java chest for everyone else — auto-populated from the registry (excludes `_nether`/
  `_the_end` children), filtered per-world by permission and a config visibility flag, each with a
  per-world icon. Selecting a world teleports directly in-process, so the creative gamemode/inventory
  swap applies with no command round-trip.
- **Menu-opener item** (a compass by default, configurable) given on join: locked to a slot,
  non-droppable, clicks cancelled, survives death — the same kid-safe pattern as `xpfarm-pizza`.
- **`/worldcrud menu`** command (permission `worldcrud.menu`, default true) so pizza can open the
  menu via a dispatched button.
- Config sections `creative-world` and `menu`; permission `worldcrud.menu` plus the runtime-
  registered per-world node `worldcrud.menu.world.<world>` (default true).
- Floodgate and Cumulus added as **soft** dependencies (`provided` scope, never shaded); without
  Floodgate everyone gets the chest menu.

### Changed

- The `worldcrud` command no longer has a command-level permission. Mutating subcommands remain
  gated on `worldcrud.admin`/`worldcrud.teleport` internally and `menu` on `worldcrud.menu`; the
  read-only `help`/`version`/`list`/`info` subcommands are now reachable by any player.

## 1.2.0 - 2026-08-29

Milestone 1 overhaul: a persistent, restart-surviving world model and a large batch of
correctness fixes.

### Added

- Persistent world registry in `worlds.yml` as the source of truth for worlds. Registered
  worlds auto-load at startup, so worlds created at runtime survive server restarts (fixes
  the headline "vanishing worlds" bug where runtime-created worlds disappeared after a
  restart). On first boot, existing on-disk worlds — including the core main/nether/end —
  are adopted into the registry.
- Core-world guardrails: `delete`, `rename`, `reset`, and `unload` are refused on the
  server's main world and its nether/end dimensions.

### Changed

- `create` now rejects an unknown world type with an error instead of silently falling back.
  The `WorldTypes` enum (`NORMAL`, `SKYBLOCK_CLASSIC`) is the single source of truth; the
  dead `config.yml` keys `allowed-types` and `default-world-type` were removed.
- Removed the in-plugin permission commands (`setpermission` / `removepermission` /
  `listpermissions` / `permissions`). WorldCRUD relies on Bukkit permission nodes and defers
  management to a permissions plugin (LuckPerms).
- Sticky-logout now restores a player's full last location (world + coordinates) and persists
  player data write-through (on quit / world change), not only on shutdown.
- World difficulty is now set per-world and persisted in the registry (the old command
  misleadingly implied per-player scope).
- Raised `api-version` to 26.1.

### Fixed

- `playerdata list` and `playerdata player` now enumerate stored entries and resolve offline
  player UUIDs correctly.
- Folder deletion is async with honest success/failure results.
- Rename now reloads correctly and is safe across filesystems.
- Reset is non-lossy.
- `info` world-border threshold reporting corrected.

## 1.1.2 - 2026-07-20

### Fixed

- Commands that take a player name now find Bedrock players. Floodgate joins a Bedrock
  account under a prefixed Java-side username (`.acarm` for a player who calls themselves
  `carm`), and `Bukkit.getPlayer` matches a prefix of the *name*, so `carm` never matched
  a name beginning with a dot. `/worldcrud tp`, `difficulty`, `setpermission`,
  `removepermission`, `listpermissions`, and `playerdata player` now try the
  Floodgate-prefixed form as well, then fall back to a case-insensitive sweep. Existing
  partial-name matching is preserved.
- A failed player lookup now lists who is online instead of dead-ending. Geyser sends no
  command-suggestion packets, so a Bedrock player has no tab completion and no other way
  to discover the prefixed username.

## 1.1.1 - 2026-07-19

### Fixed

- SHA256SUMS.txt now records bare JAR filenames instead of the build-time
  `target/` path, so `sha256sum --check` works against downloaded release assets.

## 1.1.0 - 2026-07-13

### Changed

- Updated the build baseline to Paper 26.1.2 and Java 25.
- Updated Maven compiler and shading plugins for Java 25 bytecode.
- Added GitHub Actions for tests, release JARs, SHA-256 checksums, and tagged releases.
- Verified plugin startup and command registration on the current server stack.

### Tested

- Paper 26.1.2 build 74
- Geyser 2.11.0
- Floodgate 2.2.5 build 138
- ViaVersion 5.11.0
