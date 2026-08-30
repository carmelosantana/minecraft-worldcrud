# Hidden-subsystem audit — factual map

Milestone: M1 — World persistence & deep-dive cleanup
Type: research (read-only; no `src/` changes made)
Scope: `sticky-logout`, `PlayerDataManager`, `PermissionHandler` + permission subcommands,
per-player/per-world difficulty, skyblock generators, `playerdata` subcommand.

All findings below are descriptive only. No keep/cut/document recommendations — just what IS,
with `file:line` citations. All paths under
`src/main/java/org/xpfarm/worldcrud/` unless noted.

---

## 1. Sticky-logout

### What it does
Records the *world* a player was in and, on next join, is meant to send them back to that world.
It stores **world name only — not coordinates**. The join-time teleport lands the player at
`world.getSpawnLocation()`, so a player's in-world position is not preserved.

- Quit: records the world the player is leaving (`PlayerEventListener.java:64-85`, MONITOR priority).
- World-change: updates the recorded world (`PlayerEventListener.java:90-111`, MONITOR).
- Join: 20-tick-delayed task calls `teleportToLastWorld` (`PlayerEventListener.java:28-59`, HIGH priority).
- Teleport destination is world spawn: `WorldManager.teleportToWorld` → `world.getSpawnLocation()`
  (`WorldManager.java:187-188`).

### Command / permission / config surface
- Command: `/worldcrud sticky <enable|disable|status|world <world> <enable|disable>>`
  (`WorldCRUDCommand.java:921-991`). Requires `worldcrud.admin` (line 922).
- `enable`/`disable` write `sticky-logout.enabled` and `saveConfig()` (lines 940-950).
- `world … enable/disable` writes `sticky-logout.worlds.<world>.enabled` and `saveConfig()` (lines 962-982).
- `status` reports global on/off + tracked-player count (lines 952-960).
- Config: `config.yml:9-28` — `sticky-logout.enabled: true` (global) and a commented-out
  `sticky-logout.worlds.<name>.enabled` per-world map. Defaults: global default `true`
  (`PlayerDataManager.java:130,147`); per-world default `true` when unspecified
  (`PlayerDataManager.java:133-140`).

### Persistence
- Recording during play only mutates the in-memory `lastWorldCache` (`PlayerDataManager.java:90-95`).
- The cache is written to `playerdata.yml` **only** in `onDisable` via `savePlayerData()`
  (`WorldCRUDPlugin.java:54-60`) and in `clearAllData()` (`PlayerDataManager.java:215-218`).
- It is **not** saved on quit, join, or world-change. A crash/kill loses every world change since the
  last clean shutdown.

### Functional or broken — and the notable correctness issue
Wired and compiles; events register (`WorldCRUDPlugin.java:41-42`). But the join-time teleport is
**effectively a no-op in normal operation**:

- `teleportToLastWorld` bails if the player is already in the recorded world:
  `if (player.getWorld().equals(lastWorld)) return false` (`PlayerDataManager.java:181-184`).
- The recorded "last world" is always the world the player logged out from
  (`PlayerEventListener.java:74-77`). Vanilla Minecraft already restores a returning player into
  that same logout world (at their exact logout coordinates).
- So on a normal join `player.getWorld()` == recorded last world → the equality guard fires → no
  teleport. The subsystem largely duplicates vanilla's own last-world persistence.
- The teleport only fires in edge cases where vanilla places the player somewhere other than the
  recorded world (e.g. the recorded world was deleted while offline — in which case
  `Bukkit.getWorld` returns null and it bails at `PlayerDataManager.java:172-178` after evicting the
  cache entry).
- Net effect where it *does* fire: it would replace vanilla's exact-coordinate restore with a jump
  to world spawn (position is lost), because only the world name is stored.

### Bedrock / Floodgate
No name resolution involved — keyed on `player.getUniqueId()` (`PlayerDataManager.java:93`), which is
the stable Java-side UUID Floodgate assigns Bedrock accounts. Bedrock players are handled the same as
Java players; nothing here needs the Floodgate `.` prefix.

---

## 2. PlayerDataManager (219 lines)

### What data, where, when
- Single map: `Map<UUID, String> lastWorldCache` (UUID → last world name)
  (`PlayerDataManager.java:24,29`). This is the *only* player data the class holds; it is purely the
  sticky-logout backing store.
- File: `<datafolder>/playerdata.yml`, key `last-worlds.<uuid> = <worldName>`
  (`PlayerDataManager.java:22,50-62,73-78`).
- Load: constructor → `loadPlayerData()` (`PlayerDataManager.java:26-31,36-65`). Invalid UUID strings
  are logged and skipped (lines 58-60).
- Save: `savePlayerData()` clears `last-worlds` then rewrites the whole map
  (`PlayerDataManager.java:70-85`); called only from `onDisable` and `clearAllData` (see §1).

### Surface it exposes
Read/query helpers consumed elsewhere: `getLastWorld` (Player/UUID),
`isStickyLogoutEnabled(worldName)` / `()`, `teleportToLastWorld`, `getTrackedPlayerCount`,
`removePlayerData(UUID)`, `clearAllData` (`PlayerDataManager.java:107-218`). No command talks to this
class except via the `sticky` and `playerdata` subcommands and the event listener.

### Functional or broken
Functional for what it does. `removePlayerData(UUID)` (lines 201-203) is **defined but never called**
anywhere in `src/` — dead API. There is no eviction of entries for players who no longer exist, and no
trimming; `playerdata.yml` grows unbounded across the server's lifetime (one line per distinct UUID
ever recorded). `teleportToLastWorld` prints a user-facing "Welcome back!" message
(`PlayerDataManager.java:188-189`) that, per §1, almost never triggers.

### Bedrock / Floodgate
UUID-keyed; Bedrock-safe (see §1).

---

## 3. PermissionHandler (129 lines) + `setpermission` / `removepermission` / `listpermissions`

### What permission model this is
A thin wrapper over Bukkit's runtime `PermissionAttachment` API — **in-memory, session-scoped, not
persisted**. It is not a groups/roles system and it is not LuckPerms-style.

- Registers two permission nodes at startup if absent: `worldcrud.admin`, `worldcrud.teleport`
  (`PermissionHandler.java:21-22,32-46`).
- `hasPermission` = `player.hasPermission(node) || player.isOp()`; console always returns true
  (`PermissionHandler.java:48-55`). So OP alone grants full access regardless of nodes.
- Grant/revoke operate on a per-player `PermissionAttachment` kept in
  `Map<Player, PermissionAttachment> attachments` (`PermissionHandler.java:18,65-75,121-128`).

### Command / permission surface
All three require `worldcrud.admin` (`WorldCRUDCommand.java:780,805,830`):
- `/worldcrud setpermission <player> <permission>` → `addPermission` (`WorldCRUDCommand.java:779-802`).
- `/worldcrud removepermission <player> <permission>` → `removePermission` (`:804-827`).
- `/worldcrud listpermissions <player>` → `getPlayerPermissions` (`:829-859`).
- Also `/worldcrud permissions` → `showPermissionStructure` (self status, `:774-777`,
  `PermissionHandler.java:96-119`).
- Tab-completion for set/remove only offers the two known nodes
  (`WorldCRUDCommand.java:1213-1216`), **but the handler accepts any arbitrary string** as the
  permission (`WorldCRUDCommand.java:791,816`) — you can attach any node name.

### How it interacts with Bukkit permissions
- Grants go through a real Bukkit `PermissionAttachment`, so `player.hasPermission()` reflects them
  immediately and other plugins see them — **while the player is online and the attachment lives**.
- `listpermissions` returns only the keys of *this plugin's* attachment
  (`PermissionHandler.java:77-80`), not the player's effective permission set. A player granted admin
  via OP or an external permissions plugin shows "No custom permissions set."

### Functional or broken — correctness/lifecycle issues
Grants work at runtime, but with two structural problems:

1. **No persistence.** Attachments are memory-only; there is no save/restore. A grant vanishes on
   player quit/rejoin, plugin reload, or server restart. `setpermission` is effectively temporary.
2. **`removePlayer` is never called → attachment leak.** `PermissionHandler.removePlayer(Player)`
   (`PermissionHandler.java:82-88`) is the only cleanup path, and a repo-wide search finds **zero
   callers**. The `attachments` map is keyed by the `Player` object and is never pruned (no quit
   handler), so stale `Player`→attachment entries accumulate for the plugin's lifetime.

### Bedrock / Floodgate
Target resolution uses `PlayerLookup.resolveAllowingPartial` for all three commands
(`WorldCRUDCommand.java:792,817,841`), so a Bedrock player can be named without the Floodgate `.`
prefix; `PlayerLookup` tries the raw name, then `"." + name`, then a case-insensitive/partial sweep
(`PlayerLookup.java:61-142`). On miss, `noSuchPlayerMessage` lists who is online — the documented
work-around for Bedrock players getting no tab-completion (`PlayerLookup.java:75-90`, and the class
Javadoc at `PlayerLookup.java:19-46`).

---

## 4. Per-player / per-world difficulty (`difficulty` subcommand)

### What it does
Despite "per-player" framing, it sets the **difficulty of an entire world** via
`World.setDifficulty(...)`. The optional player argument is only a way to *pick which world* (the
world that player is currently standing in); it changes difficulty for everyone in that world.

- `/worldcrud difficulty <peaceful|easy|normal|hard | 0-3> [player]`
  (`WorldCRUDCommand.java:283-359`). Requires `worldcrud.admin` (line 284).
- With a player arg: sets `targetPlayer.getWorld().setDifficulty(...)`
  (`WorldCRUDCommand.java:329-344`).
- Without: sets the sender's current world (`:347-357`); console with no player is rejected
  (`:348-351`).
- A parallel path exists under `set`: `/worldcrud set <world> difficulty <value>` →
  `handleSetDifficulty` → `world.setDifficulty(...)` (`WorldCRUDCommand.java:389-390,406-438`).

### Persistence
Not managed by the plugin. `World.setDifficulty` is applied live; Bukkit persists a world's difficulty
to that world's `level.dat`. There is no plugin-side per-world difficulty store and no per-player
difficulty state anywhere.

### Functional or broken
Functional. Parses names and numeric aliases 0-3 (`:301-322`). The `try/catch` around the string
`switch` (`:300-326`) is inert — a `switch` on a `String` cannot throw for an unknown value; the
`default` branch already handles invalid input. No correctness bug, but the naming ("per-player
difficulty") oversells it: there is no per-player scope.

### Bedrock / Floodgate
Player arg resolved via `PlayerLookup.resolveAllowingPartial` (`WorldCRUDCommand.java:331`) — same
Floodgate-prefix tolerance as §3. Tab-completion for the player slot uses online names
(`WorldCRUDCommand.java:1205-1207`).

---

## 5. Skyblock generators (`ClassicSkyblockGenerator`, `SkyblockGenerator`, `SKYBLOCK_CLASSIC`)

### What they do
Void-world chunk generators. `SkyblockGenerator` (abstract,
`generators/SkyblockGenerator.java:21`) produces pure void everywhere except spawn chunk (0,0), where
the subclass builds an island (`:29-36`). `ClassicSkyblockGenerator`
(`generators/ClassicSkyblockGenerator.java:15`) builds a 3×3 dirt/grass platform with an L-extension,
a bedrock block, and a hand-placed oak tree (`:17-75`), and on populate drops a starter chest of
survival items (`:85-116`).

- Fixed spawn: `(8.5, 104, 8.5)` above island center (`SkyblockGenerator.java:115-119`,
  constants `:23-27`).
- Starter chest placed at world `(6, 102, 7)` on the L-extension, filled with ice, lava bucket, food,
  seeds, tools, etc. (`ClassicSkyblockGenerator.java:85-116`).

### Is skyblock creation reachable and working?
**Reachable.** `/worldcrud create <name> SKYBLOCK_CLASSIC` maps through
`WorldTypes.fromString(args[2])` (`WorldCRUDCommand.java:115`) →
`WorldManager.createWorld` switch → `creator.generator(new ClassicSkyblockGenerator())` +
`generateStructures(false)` (`WorldManager.java:56-61`). After creation, a next-tick task runs
`populateSkyblockWorld` → a fresh `ClassicSkyblockGenerator().populateIsland(world, …)` which sets the
world spawn and creates the starter chest (`WorldManager.java:66-72,388-398`). `SKYBLOCK_CLASSIC` is a
real enum value (`WorldTypes.java:5`) and is advertised by `getValidTypes()` in the create usage
message and tab-completion (`WorldCRUDCommand.java:109,1196`).

Appears functional in the create path. A few correctness / consistency issues worth flagging:

1. **`config.yml allowed-types` is dead and contradicts the real types.** It lists
   `NORMAL, FLAT, ISLAND, VOID` (`config.yml:3-7`), but a repo-wide search shows this key is **never
   read** by any Java code. The actual accepted types come from the `WorldTypes` enum — only `NORMAL`
   and `SKYBLOCK_CLASSIC` (`WorldTypes.java:3-5`). So `FLAT`/`ISLAND`/`VOID` are not real, and
   `SKYBLOCK_CLASSIC` is missing from the config list.
2. **Silent fallback to NORMAL on bad type.** `WorldTypes.fromString` returns `NORMAL` for any
   unrecognized string with no error to the user (`WorldTypes.java:12-16`). Typing `SKYBLOCK`,
   `ISLAND`, `VOID`, or a typo silently creates an ordinary world; the user is told
   "Successfully created world … (NORMAL)".
3. **`setBiome` is a no-op stub.** `ClassicSkyblockGenerator.setBiome` has an empty body / placeholder
   comment (`:80-83`), so the island biome is not actually forced to PLAINS despite the call at `:43`.
4. **Populate uses a throwaway generator instance.** `populateSkyblockWorld` instantiates a *new*
   `ClassicSkyblockGenerator()` separate from the one bound to the world
   (`WorldManager.java:393`), and `populateIsland` writes blocks directly through the live `World`
   API (`SkyblockGenerator.java:145-161`). It works because the methods are effectively stateless, but
   the terrain generator and the populate step are two unrelated objects.

### Bedrock / Floodgate
No player-name handling in the generators; nothing Bedrock-specific. Skyblock worlds are ordinary
Bukkit worlds and are reachable/playable by Bedrock players like any other world.

---

## 6. `playerdata` subcommand

### What it does
Admin inspection/maintenance of the sticky-logout store (§2).

- `/worldcrud playerdata <list|clear|player <name>>` (`WorldCRUDCommand.java:993-1057`). Requires
  `worldcrud.admin` (line 994).
- `list`: prints only the *count* of tracked players — there is no enumeration of who/what
  (`:1011-1019`).
- `clear`: `clearAllData()` — wipes the in-memory cache **and** writes the emptied file immediately
  (`:1021-1024`; `PlayerDataManager.java:215-218`).
- `player <name>`: for an **online** player, shows current world, last world, and whether sticky is
  enabled for the current world (`:1026-1048`).

### Persistence
Only `clear` writes to disk (via `clearAllData`). `list`/`player` are read-only.

### Functional or broken
Works, with scope limits:
- `list` cannot actually list players (count only), and `player` resolves through
  `PlayerLookup.resolveAllowingPartial` (`:1033`) which only finds **online** players — so you cannot
  inspect the stored last-world of an offline UUID even though the data persists for them. The
  subsystem stores by UUID but the inspection command is online-only.
- `player` reports "Sticky Logout: Enabled/Disabled" based on the *current* world
  (`:1038,1043-1044`), not the recorded last world.

### Bedrock / Floodgate
`player <name>` uses `PlayerLookup.resolveAllowingPartial` (`:1033`) and the online-names miss message
(`:1046`), same Floodgate-prefix tolerance as §3/§4. Tab-completion offers online names for the
`player` sub-argument (`WorldCRUDCommand.java:1223-1227`).

---

## Cross-cutting facts

- **Two config keys are disconnected from code:** `allowed-types` (never read; §5) and the per-world
  `sticky-logout.worlds` map (read, but only matters when the near-dead join teleport fires; §1).
- **Two "never called" code paths:** `PlayerDataManager.removePlayerData` (§2) and
  `PermissionHandler.removePlayer` (§3) — the latter is the only attachment-cleanup path, so its
  absence is an active (if slow) leak.
- **Naming vs. behavior mismatches:** "sticky-logout" restores world-not-location and rarely fires;
  "per-player difficulty" is per-world; the permission "system" is ephemeral session attachments.
- **All player-targeting subcommands (difficulty, setpermission, removepermission, listpermissions,
  playerdata player) go through `PlayerLookup`,** so Floodgate/Bedrock name resolution is consistent
  across the hidden subsystems.
