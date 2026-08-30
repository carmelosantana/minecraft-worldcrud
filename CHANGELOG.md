# Changelog

All notable changes to WorldCRUD are documented here.

## 1.3.0 - 2026-08-29

Milestone 2: Reconnect — reconcile the world registry against what is on disk.

### Added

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
