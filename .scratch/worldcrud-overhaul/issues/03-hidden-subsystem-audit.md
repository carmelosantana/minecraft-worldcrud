# Hidden-subsystem audit (undocumented features)

Milestone: M1 — World persistence & deep-dive cleanup
Type: research
Status: resolved
Blocked by: —

## Question

The plugin ships several subsystems the README never mentions. Before we can decide keep / cut /
document for each (that decision is fog until this lands), we need a factual map of what they
actually do and whether they work.

Audit and report, per subsystem — what it does, its command/permission/config surface, whether it
appears functional or broken, and any correctness bugs:

- **Sticky-logout** — `config.yml sticky-logout.*`, `PlayerEventListener`, `PlayerDataManager`.
  (Persists/restores player location per world on logout/login?)
- **PlayerDataManager** (219 lines) — what player data, stored where, when.
- **PermissionHandler** (129 lines) + the `setpermission` / `removepermission` / `listpermissions`
  subcommands — what permission model is this, and how does it interact with Bukkit permissions /
  Floodgate?
- **Per-player / per-world difficulty** — the `difficulty` subcommand.
- **Skyblock generators** — `ClassicSkyblockGenerator`, `SkyblockGenerator`, `SKYBLOCK_CLASSIC`
  type, `populateSkyblockWorld`. Is skyblock creation actually reachable and working?
- **`playerdata` subcommand** — surface and behaviour.

Deliverable: findings written to `.scratch/worldcrud-overhaul/research/03-hidden-subsystems.md`,
grouped by subsystem, with file:line citations. This feeds the keep/cut/document decisions and the
doc reconciliation (fog).

## Answer

Full findings: [research/03-hidden-subsystems.md](../research/03-hidden-subsystems.md). Headlines:

- **Sticky-logout stores world name only (not location), and its join teleport is effectively dead
  code** — it bails when the player is already in the recorded (logout) world, which vanilla already
  restores. When it does fire it drops the player at world spawn (position lost).
- **PlayerDataManager persists only on clean `onDisable`** (not on quit/join/world-change), so a
  crash loses everything since last shutdown; `playerdata.yml` grows unbounded (`removePlayerData`
  never called).
- **The "permission system" is ephemeral and leaks** — a thin wrapper over Bukkit
  `PermissionAttachment`: in-memory, session-scoped, never persisted; the only cleanup method
  (`PermissionHandler.removePlayer`) has zero callers. `hasPermission` treats OP as full access.
- **"Per-player difficulty" is actually per-world** — `/worldcrud difficulty <lvl> [player]` sets
  the difficulty of that player's *world* (affects everyone in it); the player arg only selects the
  world.
- **Skyblock creation works** (`SKYBLOCK_CLASSIC` generator + starter chest reachable), but
  `config.yml allowed-types` is a key **no code ever reads**; the generator's `setBiome` is an empty
  stub.
- **`playerdata` subcommand is online-only and count-only** — can't inspect stored data for offline
  UUIDs; `list` prints only a count.
- **Bedrock/Floodgate handling is consistent** across these subsystems (all route through
  `PlayerLookup.resolveAllowingPartial`; sticky-logout is UUID-keyed).

The keep/cut/document *decision* for each subsystem stays in the fog until the bug sweep (#04) lands,
since disposition depends on both audits.
