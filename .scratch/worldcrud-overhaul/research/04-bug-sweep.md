# Deep-dive bug sweep — findings

Milestone: M1 (World persistence & deep-dive cleanup) unless noted.
Read-only audit. Source not modified.

Scope note: three items are owned elsewhere and are **excluded** here — the in-memory-only
managed-world persistence (#01), the FLAT/ISLAND/VOID vs. enum config drift (#02), and the
subsystem inventory (#03). Everything below is a *new* correctness/robustness finding.

Severity legend: **HIGH** = data loss, corruption, or server-wide failure; **MED** = wrong
behavior a user will hit; **LOW** = cosmetic, dead code, or latent.

---

## Ranked executive summary (most severe first)

1. **HIGH** — `deleteWorldFolder` ignores every `File.delete()` result → partial/corrupt world folders and inconsistent manager state.
2. **HIGH** — `renameWorld` uses `File.renameTo` (fails silently across filesystems) *and never reloads the world*, so a "successful" rename leaves the world offline.
3. **HIGH** — `resetWorld` = delete + recreate: silently drops world border / spawn / gamerules, and if recreate fails the world is gone permanently.
4. **MED-HIGH** — Heavy world create / delete / reset run synchronously on the main thread → multi-second freezes and possible watchdog crash.
5. **MED** — `WorldInfo` border-detection threshold (`< 60000000`) misreports *every* default world as having a ~29,999,984-block border.
6. **MED (security)** — `PermissionHandler.hasPermission` grants full admin to *any* non-Player sender, including command blocks and RCON.
7. **MED (leak)** — `PermissionHandler.attachments` map is never pruned on quit and is keyed by live `Player` objects.
8. **MED** — `loadWorld` never records a world type → `info` shows `UNKNOWN` and a later `reset` recreates the world as `NORMAL`.
9. **MED** — `handleSetGameMode` does not set any world default; it only nudges currently-online players, but reports success.
10. **MED** — `setpermission`/`removepermission` use transient `PermissionAttachment`s (lost on relog, never persisted) yet report success.
11. **MED** — `createWorld` on a name whose folder already exists on disk loads that folder with the *requested* generator/type, mislabeling it.
12. **MED** — `WorldTypes.fromString` silently defaults any typo to `NORMAL`; create reports success for the wrong type. (Overlaps #02.)
13. **MED** — Sticky-logout data is only flushed in `onDisable`; a crash loses every update since start.
14. **LOW/MED** — `renameWorld` orphans sticky `lastWorld` entries (still point at the old name).
15. **LOW/MED** — `PlayerDataManager.savePlayerData` NPEs if `playerdata.yml` creation failed at load.
16. **LOW** — misc: dead `clearWorld` item loop, border int overflow, no-op `setBiome`, deprecated `getDescription()`, uncleared static `instance`, permission-blind tab completion, unsynchronized manager maps.

---

## HIGH severity

### 1. `deleteWorldFolder` ignores `File.delete()` return values
**File:** `WorldManager.java:401-418` (deletes at `:412` and `:417`; recursive call result ignored at `:410`)

`file.delete()` and the recursive `deleteWorldFolder(file)` return booleans that are all
discarded. Only the final `folder.delete()` is returned, and it fails (returns `false`) if
*any* child could not be removed.

**Failure scenario:** A region file is still memory-mapped / held open by the server (common
right after unload, and the norm on Windows), or a permission issue blocks one file. Half the
world's files get deleted, `folder.delete()` fails, `deleteWorld` returns `false`. The world
is now a half-deleted corrupt folder on disk, yet `managedWorlds`/`worldTypeMap` still list it
(they are only cleaned on the success path at `:120-121`). A later `load`/`create` on that name
loads garbage.

**Fix direction:** Use `java.nio.file.Files.walkFileTree` + `Files.delete` with explicit
`IOException` handling; propagate failure; only mutate the maps after a *fully* verified delete.
**Milestone:** M1.

### 2. `renameWorld` — cross-filesystem `renameTo`, and the world is never reloaded
**File:** `WorldManager.java:130-172` (unload w/ save at `:155`, `renameTo` at `:159`)

Two distinct bugs:
- `oldFolder.renameTo(newFolder)` is platform- and mount-dependent and returns `false` (no
  exception) when source and destination are on different filesystems — e.g. the world
  container is a bind-mount/volume separate from where Java thinks the parent is, common in the
  Dockerized Legendary stack this plugin targets. On failure the world has *already* been
  unloaded (`:155`), so it silently vanishes from the running server with no rename performed.
- Even on success, the renamed folder is **never loaded back in**. `Bukkit.getWorld(newName)`
  returns `null` afterward, but `managedWorlds` now contains `newName` and the command prints
  "Successfully renamed." The world is offline until a manual `/worldcrud load`.

**Failure scenario:** Operator renames a live world; players are ejected to main spawn; the
rename either silently no-ops (cross-FS) or succeeds-but-unloaded. Either way the world appears
"gone" and the success message lies.

**Fix direction:** `Files.move(..., StandardCopyOption.ATOMIC_MOVE)` with a copy-then-delete
fallback across filesystems; on any failure re-load the original world; on success re-create
the world under the new name and re-add to Bukkit. **Milestone:** M1 (couples tightly to the
#01 persistence rework).

### 3. `resetWorld` is delete + recreate — silent data/config loss, and unrecoverable on partial failure
**File:** `WorldManager.java:210-228`

`resetWorld` captures the type, calls `deleteWorld` (which nukes the folder, see #1), then
`createWorld(worldName, worldType)` with the **default** border `-1`.

- Any configured world border, custom spawn, difficulty, PvP, time, and gamerules are lost —
  none are re-applied. The user asked to "reset terrain," not to wipe settings.
- If `deleteWorld` succeeds but `createWorld` then fails (e.g. the folder was only partially
  removed per #1, so `Bukkit.getWorld` mismatch / WorldCreator error), the world is gone with
  no recreate — permanent loss.
- For a world loaded via `loadWorld` (never in `worldTypeMap`, see #8), the type defaults to
  `NORMAL` at `:218-220`, so **resetting a skyblock world silently converts it to normal.**

**Milestone:** graduates to its **own fix ticket / M2** — needs a snapshot-and-restore of world
settings (and ideally a confirmation prompt), not just delete+recreate.

### 4. Blocking world ops on the main thread
**File:** command dispatch is main-thread; `createWorld` `WorldManager.java:31-93`,
`deleteWorld`/`deleteWorldFolder` `:95-128`/`:401-418`, `resetWorld` `:210-228`.

Bukkit dispatches commands on the main server thread. `createWorld` runs full world generation,
`deleteWorldFolder` walks and deletes an entire region tree, and `reset` does both — all
synchronously. On a sizeable world this freezes the main thread for seconds; the Paper watchdog
can declare the server hung and kill it.

**Nuance:** Bukkit world APIs are main-thread-only, so the create/unload calls themselves cannot
simply move off-thread — but the **recursive folder deletion (#1 rewrite) can and should run
async** after unload, and long operations should at least warn/measure. Flag for the persistence
rework. **Milestone:** M2 (perf), but the async folder delete lands naturally with #1 in M1.

---

## MED severity

### 5. `WorldInfo` border detection misfires on the vanilla default border
**File:** `WorldManager.java:441-450`

The vanilla default world-border diameter is **59,999,968**, which is `< 60000000`, so the
`hasBorder` branch at `:444` is taken for *every* world that has no explicit border.
`/worldcrud info <anyNormalWorld>` reports `World Border: 29999984 blocks radius` instead of
`None set`. `getWorldBorderRadius` (`:295-309`) has the same latent off-by-default problem.

**Fix direction:** Compare against the actual default (`59999968`, or use a small tolerance /
Paper's `WorldBorder` default constant) rather than a hand-picked `60000000`. **Milestone:** M1.

### 6. Any non-Player sender is treated as full admin
**File:** `PermissionHandler.java:48-55`

`hasPermission` returns `true` for everything that is not a `Player`. That is intended for the
server console, but it also covers **command blocks (`BlockCommandSender`)**, **RCON
(`RemoteConsoleCommandSender`)**, and command-minecarts. A command block can therefore run
`/worldcrud delete`, `reset`, `create`, `setpermission`, etc.

**Failure scenario:** A redstone contraption or datapack function with a command block issues
`/worldcrud delete <world>` and it executes with full privileges.

**Fix direction:** Gate the auto-allow on `sender instanceof ConsoleCommandSender` specifically,
not "not a Player." **Milestone:** M1.

### 7. `PermissionHandler.attachments` leaks and is keyed by live Player objects
**File:** `PermissionHandler.java:18`, `getAttachment` `:121-128`, `removePlayer` `:82-88`

`attachments` is a `HashMap<Player, PermissionAttachment>`. `removePlayer` exists but is **never
called** — `PlayerEventListener.onPlayerQuit` does not touch `PermissionHandler`. Every player
who is ever passed to `setpermission`/`removepermission`/`listpermissions` leaves a permanent
entry holding a strong reference to a now-invalid `Player` object → steady memory growth and
stale attachments across relogs.

**Fix direction:** Key by `UUID`; call `removePlayer` from `onPlayerQuit`. **Milestone:** M1.

### 8. `loadWorld` never records the world type
**File:** `WorldManager.java:311-337` (adds to `managedWorlds` at `:330` only)

A world brought online with `/worldcrud load` is added to `managedWorlds` but not to
`worldTypeMap`. Consequences: `info` shows type `UNKNOWN` (`WorldInfo` ctor `:433`), and a later
`reset` treats it as `NORMAL` (see #3), silently discarding a skyblock generator. **Milestone:**
M1 (will be subsumed by the #01 persisted type-map, but is a real bug today).

### 9. `handleSetGameMode` sets nothing persistent
**File:** `WorldCRUDCommand.java:547-593`

The handler decodes the gamemode, prints "Gamemode setting … noted," then only loops over
currently-online players in the world (`:583-586`). No world default is stored; new joiners get
the server default. The command's success message implies a durable per-world setting that does
not exist. **Milestone:** its own fix / M2 (needs per-world config persistence + a join listener,
or removal of the false-promise command).

### 10. `setpermission` / `removepermission` are transient and misleading
**File:** `WorldCRUDCommand.java:779-827`, backed by `PermissionHandler.addPermission`
`:65-69`

Permissions are applied through a `PermissionAttachment`, which lives only for the current
session and is never persisted. `/worldcrud setpermission Bob worldcrud.admin` reports success
but is gone the moment Bob relogs (and, per #7, leaks until then). Operators will believe grants
are sticky. **Milestone:** its own fix / M2 (either persist to config and re-apply on join, or
document + rename as a session-only grant).

### 11. `createWorld` silently adopts a pre-existing on-disk folder
**File:** `WorldManager.java:35-93` (existence check at `:43` only looks at *loaded* worlds)

The guard checks `Bukkit.getWorld(worldName)` (loaded worlds) but not whether a folder of that
name already exists in the world container. `WorldCreator.createWorld()` will then *load* the
existing folder while applying the requested generator/environment. `/worldcrud create oldnormal
SKYBLOCK_CLASSIC`, where `oldnormal` exists on disk, loads the old normal world but records it as
`SKYBLOCK_CLASSIC` and attaches the skyblock generator to already-generated chunks → mislabeled,
inconsistent world. **Fix direction:** reject (or explicitly branch on) an existing folder.
**Milestone:** M1.

### 12. `WorldTypes.fromString` silently defaults typos to `NORMAL`
**File:** `WorldTypes.java:7-17`; used at `WorldCRUDCommand.java:115`

Any unrecognized type string returns `NORMAL` with no error. `/worldcrud create foo SKYBLCOK`
(typo) creates a normal world and prints "Successfully created world: foo (NORMAL)". The user
believes they mistyped nothing. Overlaps the enum/config drift owned by **#02**, but the
*silent-accept-and-succeed* behavior is a correctness issue in its own right — create should
reject an unknown type. **Milestone:** fold into #02.

### 13. Sticky-logout data only persisted on `onDisable`
**File:** `PlayerDataManager.java` — `setLastWorld` `:90-95` mutates the cache only;
`savePlayerData` is called from `WorldCRUDPlugin.onDisable` `:59-61` and `clearAllData`
`:215-218`.

World changes and quits update the in-memory `lastWorldCache` but never write to disk until a
clean shutdown. A crash / `kill -9` / power loss loses every sticky update since startup, so
players return to stale or default worlds. **Fix direction:** write-through on `setLastWorld`
(debounced) or a periodic flush task. **Milestone:** M1 (small, and adjacent to the persistence
theme).

### 14. `renameWorld` orphans sticky `lastWorld` references
**File:** interaction between `WorldManager.renameWorld:130-172` and
`PlayerDataManager` (stores world by *name*, e.g. `:90-95`, `:172-178`)

Sticky data keys on world *name*. After a rename, every player whose `lastWorld` was the old
name now points at a non-existent world; `teleportToLastWorld` (`:172-178`) finds `null` and
silently drops the entry, so those players lose their sticky world. **Milestone:** M1 (fixed for
free if rename is reworked to re-register under the new name and migrate references).

### 15. `PlayerDataManager.savePlayerData` can NPE
**File:** `PlayerDataManager.java:36-45` (early return leaves `playerDataConfig == null`),
NPE at `:73`

If `playerDataFile.createNewFile()` throws `IOException`, `loadPlayerData` logs and returns
**without** assigning `playerDataConfig`. Any later `savePlayerData()` — including the one in
`onDisable` — dereferences `null` at `playerDataConfig.set("last-worlds", null)`. Edge (needs a
data-folder write failure), but it turns a recoverable I/O hiccup into a shutdown exception.
**Milestone:** M1 (defensive).

---

## LOW severity / latent

- **`clearWorld` dead second loop** — `WorldManager.java:243-251`: the first loop already
  removes every non-Player entity (including `Item`s); the `getEntitiesByClass(Item.class)` loop
  at `:250` is redundant. Harmless. M1 cleanup.
- **Border integer overflow** — `WorldManager.java:78` & `:289`: `borderSize * 2` is int
  arithmetic before widening to the `double` param; a border radius above ~1.07e9 overflows
  negative and `setSize` throws. Command validates only `> 0` (`WorldCRUDCommand.java:121`,
  `:903`). Edge. M1.
- **`setBiome` is a no-op placeholder** — `ClassicSkyblockGenerator.java:80-83`: the island
  biome is never actually set despite the "plains" comment, so grass/mob behavior follows
  whatever the void default biome is. Cosmetic/gameplay. M2.
- **Deprecated `getDescription()`** — `WorldCRUDCommand.java:753`: deprecated on Paper 26.x in
  favor of `getPluginMeta()`. Still works; flag for the modernization pass. M1/M2.
- **Static `instance` never cleared** — `WorldCRUDPlugin.java:27`: not nulled in `onDisable`;
  minor concern for `/reload`-style re-init and holds the old plugin instance. M1.
- **Permission-blind tab completion** — `WorldCRUDCommand.java:1141-1277`: completions for
  `create`/`delete`/`reset`/permission subcommands are offered regardless of the sender's
  permissions (minor info disclosure; execution is still gated). M2.
- **Unsynchronized manager maps** — `WorldManager.java:18-19`: `managedWorlds` (`HashSet`) and
  `worldTypeMap` (`HashMap`) are unguarded. Safe *today* because all mutation is main-thread, but
  becomes a data race the moment any world op (e.g. the async folder delete in #4) touches them
  off-thread. Note for the #01/#4 rework. M1/M2.
- **`getPlayerPermissions` shows only plugin-attachment perms** — `PermissionHandler.java:77-80`
  / `WorldCRUDCommand.java:848`: `listpermissions` reflects only perms added via this plugin, not
  effective perms from groups/op, which can mislead an operator debugging access. Documented as
  "custom permissions," so LOW. M2.

---

## Geyser / Floodgate-era assessment

- Player-name resolution is handled correctly: every player-target command routes through
  `PlayerLookup.resolveAllowingPartial` (`WorldCRUDCommand.java:212, 331, 792, 817, 841, 1033`),
  which tries the raw name, the Floodgate `.`-prefixed form, then a case-insensitive/partial
  sweep. No remaining raw `Bukkit.getPlayer`/`getPlayerExact` call sites were found outside
  `PlayerLookup`. The 1.1.2 dot-prefix fix looks complete.
- `getOnlinePlayerNames()` (`:1279-1283`) returns the true (prefixed) Java-side names, so
  tab-completing a Bedrock target works for Java operators; Bedrock players get no suggestion
  packets from Geyser regardless, which the `noSuchPlayerMessage` correction path already
  accounts for.
- No dependence on a removed/older Geyser/Floodgate API surface was found in this plugin — it
  never calls Geyser/Floodgate APIs directly; it only tolerates the username prefix. The only
  Paper-version smell is the deprecated `getDescription()` above.
