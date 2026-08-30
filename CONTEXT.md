# WorldCRUD — Domain Glossary

Canonical vocabulary for the WorldCRUD plugin. Glossary only — no implementation detail.

## World registry
The persistent source of truth for worlds, stored in `worlds.yml` in the plugin data folder. It
survives server restarts and drives which worlds load at startup. Replaces the previous in-memory-only
world tracking (whose loss across restarts was the "vanishing worlds" bug).

## Managed world
A world tracked in the **world registry**. In WorldCRUD, *every* world is managed — including the
vanilla main world and its nether/end. Being managed means the registry records the world and can
apply its border/spawn/auto-load; it does **not** by itself grant destructive operations (see **core
world**).

## Core world
The server's default (`level-name`) world and its `-nether` / `-the_end` dimension worlds. Core worlds
are managed like any other for border/spawn, but are **protected**: `delete`, `unload`, `rename`, and
`reset` are refused, and they always auto-load. Bukkit itself forbids unloading the default world, and
deleting it would brick the server.

## Adoption
The first-boot migration step where WorldCRUD scans the world container and registers every on-disk
world folder it finds (including core worlds) that isn't already in the registry. Adopted worlds
default to `NORMAL` with no generator until corrected (see **reconnect**).

## Auto-load
A per-world flag (default on) controlling whether a registered world is loaded during plugin enable.
A non-core world may be marked "no auto-load" to stay registered but **dormant** (loaded on demand).
Core worlds are force-on.

## Missing world / orphaned world
- **Missing world:** a world in the registry whose folder is absent on disk at load time. It is
  flagged and skipped (enable never fails), left for reconnect.
- **Orphaned world:** a world folder present on disk that is not in the registry (e.g. copied in
  manually after first boot). Discovered and re-registered by **reconnect**.

## Sticky-logout
A feature that returns a player to the exact **location** (world + coordinates) where they last logged
out. Per-world configurable in `config.yml`. Backed by `PlayerDataManager`, which persists player data
write-through (on quit / world-change), not only on shutdown. (Historically it stored only the world
name and its restore was non-functional — fixed in M1.)

## World difficulty
The difficulty of a specific world, set by name via WorldCRUD and persisted in the registry. Note:
this is **per-world**, not per-player — Minecraft has no native per-player difficulty. (The old
`difficulty` command misleadingly implied per-player scope.)

## Permissions
WorldCRUD does **not** implement its own permission storage. It relies on Bukkit permission nodes
(`worldcrud.admin`, `worldcrud.teleport`, …) and defers real permission management to a dedicated
plugin (LuckPerms). The former in-plugin `setpermission`/`removepermission`/`listpermissions` commands
were removed.

## Creative world
A single shared **superflat (FLAT)** world for building (milestone M4), auto-created and registered
like any managed world. Entering forces CREATIVE gamemode and swaps the player into a **separate
creative inventory**; leaving restores their prior gamemode and survival inventory (so creative-spawned
items never reach survival). Calm environment: no hostile mobs, no PvP, no explosions/fire, always day.
Opts out of **sticky-logout** (players return to the main world on login, not into creative).

## Reconnect
The manual operation (milestone M2) that reconciles the registry against disk: adopts **orphaned**
worlds, corrects an adopted world's type/generator (so e.g. a skyblock world reloads with its
generator rather than as plain `NORMAL`), and surfaces **missing** worlds. Non-destructive (loads +
registers only, never deletes/moves files) and report-first. Command: `/worldcrud reconnect [<name>
[type]]`.

## Marker file
A small file WorldCRUD writes inside every world folder it **creates**, recording the world's type and
generator id. Lets **reconnect** auto-detect the correct type for a plugin-made world that became
orphaned, instead of the admin having to remember it. Worlds without a marker (external copies, or
worlds created before marker-writing existed) fall back to an admin-supplied type.

## Forget
The explicit admin action (`/worldcrud forget <name>`) that removes a **missing** world (registry
entry whose folder is gone) from the registry. Reconnect never auto-purges missing entries — the
folder might return — so removal is always a deliberate `forget`.

## World type
A value of the `WorldTypes` enum. The canonical supported set is **`NORMAL`, `SKYBLOCK_CLASSIC`, `FLAT`,
and `SKYBLOCK_ISLAND`** — `FLAT` is a real superflat generator added by M4 for the creative world
(ticket #07); `SKYBLOCK_ISLAND` (Chip 0) is a survival aquatic twin-islet skyblock generator sharing one
lagoon between two land islets; the old silently-defaulting `ISLAND`/`VOID` were removed and are not
supported. The enum is the single source of truth for valid types; the old `config.yml allowed-types`
key is removed. An unknown type on `create` is rejected with an error (no silent fallback); a *missing*
type arg defaults to `NORMAL`.
