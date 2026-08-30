# WorldCRUD internals — map for a player-owned skyblock feature

Read-only research. Every non-obvious claim cites `file:line`. Paths are relative to the
repo root (`src/main/java/org/xpfarm/worldcrud/...`). All line numbers are from the source
as read on this branch (`claude/clever-hodgkin-c5b9a5`).

**Headline finding:** WorldCRUD has **no notion of an owner, creator, or per-player
world association anywhere**. `WorldEntry` carries no UUID. There is **no access-control or
allow-list on entering a world** — any player with `worldcrud.teleport` (or a menu button)
can teleport into any loaded world. Worlds are a flat, admin-managed, name-keyed registry.
A `grep` for `owner|invite|whitelist|allowlist|access|consent|creator` across `src/main/java`
returns zero domain hits; `UUID` appears only in the player-data / inventory subsystems
(`PlayerDataManager`, `WorldInventoryService`, `LogoutLocation`), never tied to a world.

---

## 1. World registry & persistence

### WorldEntry — the exact persisted fields
`WorldEntry.java:33-40` — the complete field list (immutable, final):
- `String name` — world name (also the on-disk folder name and Bukkit name).
- `WorldTypes type` — `NORMAL | SKYBLOCK_CLASSIC | FLAT` (`WorldTypes.java:5-8`).
- `World.Environment environment` — `NORMAL | NETHER | THE_END`.
- `String generator` — generator id, `null` for NORMAL, `"SKYBLOCK_CLASSIC"` / `"FLAT"` otherwise.
- `int borderRadius` — `-1` = no border.
- `Spawn spawn` — nullable spawn override (`x,y,z,yaw,pitch`; nested class `WorldEntry.java:232-315`).
- `Difficulty difficulty` — nullable (leave world default).
- `boolean autoLoad` — load this world on boot.

**There is no `owner` / creator / player field.** The constructor, the `with*` copy helpers
(`WorldEntry.java:70-97`), `toMap()` (`:103-117`), `fromMap()` (`:124-133`), `equals`/`hashCode`
(`:202-219`) all enumerate exactly those eight fields.

### Serialization in worlds.yml
- One YAML section per world under the top-level `worlds` key, keyed by world name.
  `WorldRegistry.save()` writes `yaml.set("worlds." + name, entry.toMap())` (`WorldRegistry.java:99-116`).
- `toMap()` emits `type`, `environment`, `generator` (kept present even when null), `border-radius`,
  `spawn` (only if non-null), `difficulty` (only if non-null), `auto-load` (`WorldEntry.java:103-117`).
- `load()` reads `worlds.<name>` sections, flattens each via `sectionToMap` and calls
  `WorldEntry.fromMap` (`WorldRegistry.java:73-92`, `:119-130`). Parsing is defensive: unknown
  enums default/skip and log, never crash (`WorldEntry.java:135-172`).
- The file lives at `<plugin data folder>/worlds.yml` (`WorldRegistry.java:62`). It is rewritten
  **on every mutation** (write-through) and as a safety save on disable
  (`WorldCRUDPlugin.java:108-109`). Every mutation method calls `save()` — `register`, `remove`,
  `rename`, `updateType`, `updateBorder`, `updateSpawn`, `updateDifficulty`, `setAutoLoad`
  (`WorldRegistry.java:328-391`).
- In-memory store is a `ConcurrentHashMap<String,WorldEntry>` (`WorldRegistry.java:48`).

### How a new world is created & registered (create flow)
`WorldManager.createWorld(name, type, borderSize)` (`WorldManager.java:103-181`):
1. Reject blank name (`:104`), reject if already loaded (`:111`), reject if a world **folder
   already exists on disk** (`:119`, via `worldFolderExistsOnDisk` → `WorldFolders.resolveExisting`,
   `:201-203`) — a create never adopts a stray folder.
2. Build a `WorldCreator`, force `environment = NORMAL` (`:127`), attach the generator for the type
   via `WorldGenerators.idFor` + `attach` (`:133-134`).
3. `creator.createWorld()` (`:139`). For `SKYBLOCK_CLASSIC`, schedule island population next tick
   (`:142-147`).
4. Apply border if requested (`:150-156`).
5. Add to in-memory `managedWorlds` / `worldTypeMap` (`:158-159`).
6. Write a per-world marker file into the folder (`:164`, see §below).
7. **Register to the registry:** `registry.register(new WorldEntry(name, type, environment,
   generatorId, border?, null /*spawn*/, null /*difficulty*/, true /*autoLoad*/))` (`:168-170`).
   Note the two `null`s and the hardcoded `true` — this constructor call is the single create-time
   seam where an `owner` argument would have to be threaded.

There is a 2-arg overload `createWorld(name, type)` that defaults border to `-1`
(`WorldManager.java:99-101`) — this is what `CreativeWorldService` uses.

### World-name constraints / uniqueness
- Uniqueness is by name only, enforced at create time: not-already-loaded (`WorldManager.java:111`)
  and no-folder-on-disk (`:119`). Registry map is keyed by name so a re-register overwrites.
- There is **no charset / length / reserved-word validation** beyond trim + non-empty
  (`WorldManager.java:104-108`). Core worlds (main + `_nether` + `_the_end`) are guarded against
  delete/rename/reset/type-change (`WorldRegistry.coreWorldNames` `:308-310`, `isCore` `:317-324`;
  guards in `WorldManager` and `WorldCRUDCommand`).
- **Relevant to per-player islands:** nothing today namespaces or shapes world names per player;
  a feature would invent its own naming convention (e.g. `skyblock_<uuid>`), and would want to add
  validation so player-supplied names cannot collide with core/managed worlds.

### Paper dimension-layout resolver (where folders live on disk)
`WorldFolders.java` is the pure, server-free resolver. Two layouts recognized:
- **Classic:** `<container>/<name>` (`WorldFolders.java:80-82`).
- **Dimension (Paper 26.1):** `<container>/<primary>/dimensions/minecraft/<name>`
  (`dimensionsDir` `:60-65`, checked in `resolveExisting` `:84-90`).
- `looksLikeWorldFolder` treats a dir as a world if it has `level.dat`, `region/`, `data/`, or
  `paper-world.yml` (`:45-53`). `resolveExisting` returns the first matching layout or `null`
  (`:76-92`). Primary world name is `Bukkit.getWorlds().get(0).getName()`
  (`WorldRegistry.java:197-203`, `WorldManager.java:188-190`).

### Startup sequence
`WorldCRUDPlugin.initializeWorldRegistry()` (`WorldCRUDPlugin.java:85-102`): `load()` →
if empty `adoptOnDiskWorlds()` (first boot) → always `adoptLoadedWorlds()` (core worlds Paper
pre-loaded) → `autoLoadWorlds()` → `save()`. Adoption always creates entries with **no owner** and
`autoLoad=true` (`WorldRegistry.java:185-186`, `:226-227`).

### Where an `owner` (UUID) field would attach
- **Data model:** add `UUID owner` (nullable) to `WorldEntry` — field (`WorldEntry.java:33-40`),
  constructor (`:42-58`), a `withOwner` helper, getter, `toMap`/`fromMap` (`:103-133`, serialize as
  the UUID string under an `owner` key), and `equals`/`hashCode` (`:202-219`).
- **Persistence:** free once `WorldEntry` carries it — `WorldRegistry.save/load` are generic over
  `toMap`/`fromMap`. Optionally add `registry.updateOwner(name, uuid)` mirroring the other
  `update*` mutators (`WorldRegistry.java:346-391`) and/or an index `Map<UUID,String>` for
  one-per-user lookup (see §Hook points).
- **Write site:** the `registry.register(...)` call in `createWorld` (`WorldManager.java:168-170`)
  — the create path would need an owner parameter threaded from the command.
- **Adoption caveat:** `adoptOnDiskWorlds` / `adoptLoadedWorlds` create ownerless entries
  (`WorldRegistry.java:185-186`, `:226-227`); admin-created and legacy worlds stay ownerless, which
  is fine (owner == null → not a player island).

---

## 2. Skyblock creation path

- `WorldTypes.SKYBLOCK_CLASSIC` → generator id `"SKYBLOCK_CLASSIC"` via
  `WorldGenerators.idFor` (`WorldGenerators.java:40-49`).
- `WorldGenerators.attach` maps that id to `new ClassicSkyblockGenerator()` and disables vanilla
  structures (`WorldGenerators.java:56-73`). Same map is used on create, auto-load, reload, reset —
  single source of truth so a skyblock world never silently degrades to NORMAL.
- `ClassicSkyblockGenerator extends SkyblockGenerator extends ChunkGenerator`
  (`ClassicSkyblockGenerator.java:14`, `SkyblockGenerator.java:21`). Generator produces **pure void
  except the spawn chunk (0,0)** (`SkyblockGenerator.java:29-36`); the island is a small L-shaped
  dirt/grass platform with an oak tree at island center (`ClassicSkyblockGenerator.java:17-75`).
  Constants: `ISLAND_CENTER_X/Z = 8`, `ISLAND_HEIGHT = 100` (`SkyblockGenerator.java:23-27`).
- **Spawn point IS set.** `getFixedSpawnLocation` returns `(8.5, 104, 8.5)`
  (`SkyblockGenerator.java:115-119`), and `populateIsland` calls `world.setSpawnLocation(...)` for
  the spawn chunk (`SkyblockGenerator.java:129-135`). Note this sets the **live world** spawn but
  does **not** persist a `Spawn` override into the registry `WorldEntry` (registry entry is created
  with `spawn=null` at `WorldManager.java:168-170`).
- **Starter chest:** `ClassicSkyblockGenerator.populateIsland` places a chest with ice, lava
  bucket, food, seeds, tools near the island (`ClassicSkyblockGenerator.java:78-108`;
  `createStarterChest` `SkyblockGenerator.java:145-161`). Population is scheduled one tick after
  create, main-thread (`WorldManager.java:142-147`, `:1004-1015`).
- End-to-end create for a skyblock world is identical to §1's create flow — only the type differs.
  A player-owned island would call the exact same `createWorld(name, SKYBLOCK_CLASSIC)` path.

---

## 3. Command & permission surface

### Subcommands (dispatch table `WorldCRUDCommand.java:64-119`)
`create, delete, rename, teleport|tp, tpall, difficulty, set, setspawn, reset, clear, save, load,
reconnect, forget, info, list, help, version, reload, debug, border, sticky, playerdata, menu`.

### Permission gating (nodes: `WorldCRUDCommand.java:22-23`)
- `worldcrud.admin` (default **op**, `plugin.yml:17-19`) — required by essentially every mutating /
  management subcommand via `requireAdmin` (`:33-39`): create, delete, rename, tpall, difficulty,
  set, setspawn, reset, clear, save, load, reconnect, forget, reload, debug, border, sticky,
  playerdata. Also required to `tp` **another** player (`:241`).
- `worldcrud.teleport` (default **op**, `plugin.yml:20-22`) — required by `tp`/`teleport` for self
  (`requireTeleport` `:41-47`, `:228`).
- `worldcrud.menu` (default **true**, `plugin.yml:23-25`) — required by `menu` subcommand
  (`:1183`, `MenuService.USE_PERMISSION` = `"worldcrud.menu"` `MenuService.java:45`). This is the
  **only** player-facing (non-op-default) command node.
- `worldcrud.menu.world.<world>` — **dynamic, runtime-registered** per-world node, default **true**
  (`MenuService.registerWorldPermission` `:189-194`; documented in `plugin.yml:26-29`). Controls
  menu visibility per world (see §5).
- `info`, `list`, `version`, `help` have **no permission gate** — any sender.
- The `worldcrud` command itself has **no command-level permission** (`plugin.yml:31-38`), by
  design so subcommands self-gate and pizza can dispatch low-privilege ones.

### How `create <name> <type>` is parsed/guarded today (admin-only)
`handleCreateCommand` (`WorldCRUDCommand.java:122-176`):
- First line `if (!requireAdmin(sender)) return true;` (`:123`) — **admin-only today**.
- Args: `args[1]` = name (no tab-completion / no validation, `:133`, `:1296`); `args[2]` = optional
  type (absent → NORMAL; unrecognized → loud reject; valid → use) (`:138-149`); `args[3]` = optional
  positive-int border radius (`:151-163`). Then `worldManager.createWorld(name, type, border)`
  (`:165`).

### How a player-facing create command could slot in
- Two clean options: **(a)** a new subcommand (e.g. `myisland` / `island create`) gated on a new
  node like `worldcrud.island` (default true), or **(b)** relax `create` to accept a lower node when
  type is `SKYBLOCK_CLASSIC` and enforce one-per-user + naming.
- Argument shape for a player command is naturally **zero-arg** ("create my island") — the plugin
  derives the world name from the player UUID and forces `SKYBLOCK_CLASSIC`, rather than trusting a
  player-supplied name. The command handler is the enforcement point for "one active skyblock per
  user" (query the registry/owner index before creating).
- Mirror the existing pattern: a `requireIsland(sender)`-style guard method next to `requireAdmin`
  / `requireTeleport` (`WorldCRUDCommand.java:33-47`), plus a `case` in the dispatch switch
  (`:64-119`) and tab-completion entries (`:1288-1291`).

---

## 4. Teleport & world entry

### How teleport works
- Core primitive: `WorldManager.teleportToWorld(player, worldName)` (`WorldManager.java:430-447`).
  It looks up the loaded world, and teleports the player to `world.getSpawnLocation()` — **no access
  check of any kind.** Returns false only if the world isn't loaded.
- Command path: `handleTeleportCommand` gates on `worldcrud.teleport` (self) or additionally
  `worldcrud.admin` (other player) (`WorldCRUDCommand.java:227-276`).
- Menu path: `MenuService.select` re-checks the per-world menu permission then calls
  `teleportToWorld` directly, in-process (`MenuService.java:205-219`).

### Access control on entering a world — NONE today
- `teleportToWorld` performs no owner/allow-list/consent check (`WorldManager.java:430-447`).
- The only "gate" is the per-world **menu** permission `worldcrud.menu.world.<world>`, and it only
  filters what shows in the menu and is re-checked at menu-select (`MenuService.java:148-151`,
  `:210-213`) — it does **not** guard the `tp` command, direct API teleport, portals, respawns, or
  `/spawn`-style movement. It is a visibility filter, not an entry gate.
- A player-owned-island "others can't visit unless invited" rule therefore has **no existing
  enforcement seam on the teleport path** — it must be added (see §Hook points).

### Gamemode / inventory swap on entering a managed world
Triggered purely by **world change**, not by the teleport call:
- `PlayerEventListener.onPlayerChangedWorld` (`PlayerEventListener.java:150-187`) fires on
  `PlayerChangedWorldEvent` (MONITOR). It compares from/to against
  `CreativeWorldService.isCreativeWorld(name)` (`:156-164`) and calls `enterCreative` /
  `leaveCreative`.
- `enterCreative` (`:193-200`): remembers prior gamemode, `swapProfiles(survival→creative)`, forces
  `GameMode.CREATIVE`. `leaveCreative` (`:206-212`): swap back, restore prior gamemode.
- Join and quit are also reconciled (`onPlayerJoin` `:47-95`, `onPlayerQuit` `:100-121`) using the
  persisted active profile — anti-dupe logic in `WorldInventoryService.reconcileJoin`
  (`WorldInventoryService.java:118-136`).
- `isCreativeWorld` matches **only the single configured creative world name**
  (`CreativeWorldService.java:65-73`). It is not a general per-world gamemode system. A skyblock
  island that wants forced gamemode / inventory isolation would need either to be recognized by an
  analogous predicate or a generalization of this same world-change hook.
- Explosion/fire suppression in the creative world is a separate listener keyed the same way
  (`CreativeWorldListener.java:34-50`).

---

## 5. Menu surface (world selection / visibility)

- Content is built from the **registry**, not from `Bukkit.getWorlds()`:
  `MenuService.buildMenu` iterates `worldManager.getRegistry().all()` (`MenuService.java:105-123`).
- Pure filter `buildEntries` (`MenuService.java:131-159`) decides visibility, in order:
  1. exclude `_nether` / `_the_end` dimension children (`:139-141`, `isDimensionChild` `:161-163`);
  2. exclude config-hidden worlds (`config.isVisible(name)` `:142-144`, `MenuConfig.java:36-39`);
  3. **exclude worlds that are not currently loaded** (`isLoaded.test(name)` `:145-147`, wired to
     `Bukkit.getWorld(name) != null` `:121`);
  4. exclude worlds the player lacks `worldcrud.menu.world.<name>` for (`:148-151`);
  5. resolve icon by config override → creative → type default (`resolveIcon` `:165-182`);
  6. sort by config `order` then alphabetically (`:155-158`).
- Per-world permission is registered at build time with default true
  (`registerWorldPermission` `:189-194`).
- Rendering: Bedrock (Floodgate Cumulus form) vs Java chest chosen by `rendererFor`
  (`:196-201`); selection funnels through `MenuService.select` → `teleportToWorld`
  (`:205-219`). Renderers live in `render/*` and are not access-relevant.
- **Where a "my island / invited islands" entry hooks in:** `buildEntries`
  (`MenuService.java:131-159`) is the single, pure, unit-tested place that decides which worlds a
  player sees. Owner/invite filtering (show my own island + islands I'm invited to; hide others)
  belongs here as an added predicate, mirroring the existing permission predicate. Because it is
  static and takes injected predicates, an `owner`/`invited` check can be threaded in the same way
  `hasPermission` / `isLoaded` already are (`:134-135`, call site `:116-121`).

---

## 6. Cross-plugin dispatch (pizza)

- WorldCRUD exposes **no Java API** for teleport/create; the integration contract is command
  dispatch. The command has aliases `wcrud`, `wc` (`plugin.yml:31-34`).
- The `worldcrud` command carries **no command-level permission** (`plugin.yml:31-38`); each
  subcommand self-gates. So another plugin (pizza) can dispatch `worldcrud menu` for a player who
  holds only `worldcrud.menu` (default true) — this is explicitly the documented design
  (`plugin.yml:36-38`, `WorldCRUDCommand.java:1178-1194`).
- Dispatching `worldcrud tp %world%` **as the player** requires that player to hold
  `worldcrud.teleport` (default op) — so a player-run dispatch is refused unless the node is
  elevated (`WorldCRUDCommand.java:228`). Dispatching `worldcrud create ...` as a player is refused
  (admin-only, `:123`). Console/elevated dispatch bypasses this.
- **Implication for the feature:** any player-facing island command must default to a
  player-holdable node (like `worldcrud.menu` does) so pizza can dispatch it run-as-player without
  op. A new node such as `worldcrud.island` default true is the natural fit.

---

## 7. Config keys (worlds / creative / limits conventions)

From `src/main/resources/config.yml` and the code that reads them:
- `debug-mode` (bool) (`config.yml:1`; `WorldCRUDPlugin.java:39`).
- `creative-world.enabled` / `.name` / `.icon` (`config.yml:11-17`; parsed
  `CreativeWorldService.CreativeSettings.from` `CreativeWorldService.java:150-171`). This is the
  closest existing precedent for a **single-purpose world feature toggle + name + icon**. There is
  **no `max-per-player` / player-create toggle / limit key anywhere** today.
- `menu.enabled` / `.title` / `.item.{enabled,material,name,slot}` / `.worlds.<world>.{visible,icon,
  order}` (`config.yml:25-45`; parsed `MenuConfig.from` `MenuConfig.java:56-121`).
- `sticky-logout.enabled` and `sticky-logout.worlds.<world>.enabled`
  (`config.yml:52-68`; read by `PlayerDataManager`; written by
  `CreativeWorldService.ensureStickyOptOut` `CreativeWorldService.java:118-125` and by
  `/worldcrud sticky` `WorldCRUDCommand.java:1004-1046`).
- Config is written back via `plugin.getConfig().set(...)` + `saveConfig()` (e.g.
  `CreativeWorldService.java:121-122`, `WorldCRUDCommand.java:1005-1007`). A future
  `skyblock.enabled` / `skyblock.max-per-player` / `skyblock.world-name-prefix` section would follow
  the `creative-world` shape and be parsed into a record like `CreativeSettings`.

---

## Hook points for player-owned skyblock

Smallest concrete set of seams (file + method) where the four new behaviors attach:

**Owner tracking (UUID on a world)**
- `WorldEntry.java:33-58` — add nullable `UUID owner` field + constructor arg + `withOwner()`.
- `WorldEntry.java:103-133` — serialize/parse `owner` in `toMap`/`fromMap`.
- `WorldEntry.java:202-219` — include in `equals`/`hashCode`.
- `WorldManager.createWorld` `WorldManager.java:168-170` — the `registry.register(new WorldEntry(...))`
  call; thread the owner through (add an owner param to `createWorld`).
- Optional: `WorldRegistry` `:346-391` — add `updateOwner(name, uuid)` and an in-memory
  `Map<UUID,String> ownerIndex` maintained in `register`/`remove`/`rename` (`:328-344`) for O(1)
  "does this user already own an island?" lookups.

**One-active-skyblock-per-user enforcement**
- New command handler in `WorldCRUDCommand` (add a `case` at `:64-119` + a handler like the others).
  Before calling `createWorld`, query the owner index / scan `registry.all()`
  (`WorldRegistry.java:408-410`) for an existing `SKYBLOCK_CLASSIC` entry owned by the player;
  refuse if present. This is the natural single enforcement point.

**Player-facing create**
- Add a subcommand + handler in `WorldCRUDCommand.java` (dispatch `:64-119`; model on
  `handleCreateCommand` `:122-176` but gate on a new player-holdable node, not `requireAdmin`).
- Declare the node in `plugin.yml:16-29` (e.g. `worldcrud.island: default: true`) so pizza can
  dispatch it run-as-player (matches the `worldcrud.menu` pattern).
- Derive the world name from the player UUID (do not trust player input); force
  `WorldTypes.SKYBLOCK_CLASSIC`; add name-collision/validation guarding against core/managed names
  (today only trim+non-empty exists, `WorldManager.java:104-108`).

**Invite-gated access (consent teleport)**
- **Enforcement seam is missing today** — must be added at the teleport primitive:
  `WorldManager.teleportToWorld` (`WorldManager.java:430-447`) has no access check. Add an
  owner/invite gate here (or in a wrapper the command + menu both call), since both the `tp` command
  (`WorldCRUDCommand.java:227-276`) and the menu (`MenuService.select` `:205-219`) funnel through it.
- Menu **visibility** filter: `MenuService.buildEntries` (`MenuService.java:131-159`) — add an
  owner/invited predicate alongside the existing `hasPermission`/`isLoaded` predicates (injected at
  `:116-121`) so a player only sees their own island + islands they were invited to.
- Invite state itself is greenfield — no store exists. It would be a new per-world (or per-owner)
  structure; the simplest home is a new field on `WorldEntry` (e.g. `Set<UUID> invited`) persisted
  the same way as everything else, or a sibling YAML store like `inventories.yml`
  (`WorldInventoryService.java:60-84` is the pattern for a standalone write-through store).

**Optional forced-gamemode/isolation parity with creative**
- If islands should force a gamemode or isolate inventory like the creative world, generalize the
  world-change hook `PlayerEventListener.onPlayerChangedWorld` (`PlayerEventListener.java:150-187`)
  and the `CreativeWorldService.isCreativeWorld` predicate (`CreativeWorldService.java:65-73`) — but
  this is not required by the stated feature (owner + one-per-user + invite-gated visit).
