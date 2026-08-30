# M1 scope & subsystem disposition (keep / cut / document / fix)

Milestone: M1 — World persistence & deep-dive cleanup
Type: grilling
Status: resolved
Blocked by: —

## Question

Graduated from the fog now that both M1 audits are in — the hidden-subsystem audit
([#03](03-hidden-subsystem-audit.md)) and the bug sweep ([#04](04-deep-dive-bug-sweep.md)). Decide
what M1's `/sdd` chip actually scopes.

**Part A — subsystem disposition.** For each undocumented subsystem, decide keep-and-fix / cut /
document-as-is:
- **Sticky-logout** — join teleport is dead code and loses position; keep-and-fix (persist full
  location, fix the fire condition), cut entirely, or leave as-is + document its limits?
- **Permission subcommands + PermissionHandler** — ephemeral, leaky, OP-blind, `setpermission`
  lies about persistence. Cut (defer to a real permissions plugin like LuckPerms), or make it real
  (persist + prune)?
- **Difficulty subcommand** — it's per-world, not per-player. Rename/redocument as world difficulty,
  or build true per-player difficulty?
- **`playerdata` subcommand** — online/count-only. Extend to offline UUIDs, or trim?
- **Skyblock generators / `SKYBLOCK_CLASSIC`** — keep/cut is **already settled by #02**: skyblock
  stays a supported, public type. Remaining here: fix the empty `setBiome` stub (or accept it) and
  decide how deeply to document skyblock. Not a keep/cut question anymore.

**Part B — bug scope.** From #04's list, confirm which fixes land in M1's chip vs. graduate:
- M1 core (recommend): folder-delete correctness (#1), rename reload (#2), `WorldInfo` border
  threshold (#5), `hasPermission` non-Player security hole (#6), attachment leak (#7), `loadWorld`
  type recording (#8), `createWorld` folder-adoption mislabel (#11), plus the LOW cleanups.
- Candidates to graduate to their own fix ticket / later milestone: `resetWorld` data-loss redesign
  (#3), moving heavy world ops off the main thread (#4), `handleSetGameMode` (#9), permission
  persistence (#10) — several of these fold into the Part A dispositions.

**Part C — doc reconciliation.** Confirm README / `config.yml` / CHANGELOG get reconciled to the
decided true surface as part of M1 (pairs with [#02](02-world-types-and-config-drift.md)).

Output: a crisp M1 scope statement + per-subsystem disposition — the backbone of M1's `/sdd` spec.

## Answer

Resolved via grilling. **This closes M1 — the spec is now complete (see #01, #02, #10).**

### Part A — subsystem dispositions

- **Sticky-logout → KEEP & FIX.** Persist the full logout **location** (world + coordinates, not just
  world name), fix the dead login-restore fire condition so players actually return where they logged
  out, and flush `PlayerDataManager` on quit / world-change (not only on disable — fixes the
  crash-loss). Genuinely useful now the registry reliably reloads worlds.
- **Permission subsystem → CUT, defer to LuckPerms.** Remove `setpermission` / `removepermission` /
  `listpermissions` and `PermissionHandler`. Command permission checks use Bukkit
  `sender.hasPermission(...)` directly. This **removes three bugs outright**: the non-Player admin
  security hole (#6), the attachment leak (#7), and the false-persistence reporting (#10).
- **Difficulty → REDOCUMENT as world difficulty.** Keep the real behaviour (sets a world's
  difficulty), fix the command name/help to say *world* difficulty, drop the misleading per-player
  framing, and persist difficulty in the registry.
- **`playerdata` subcommand → FIX MINIMALLY.** `list` enumerates stored entries; `player <name>`
  resolves offline UUIDs. Backed by the same `PlayerDataManager` flush fix as sticky-logout.
- **Skyblock → (settled by #02: kept public).** Fix the empty `setBiome` generator stub and document
  skyblock creation.

### Part B — bug scope (from #04)

**In M1:** folder-delete correctness (#1), `renameWorld` reload + cross-FS safety (#2), `WorldInfo`
border threshold (#5), `loadWorld` records type (#8), `createWorld` folder-adoption mislabel (#11),
`handleSetGameMode` false success (#9), and the **`resetWorld` non-lossy redesign (#3)** — cheap now
the registry stores type/generator/border/spawn, so reset recreates from registry fields and reattaches
the skyblock generator. Plus the LOW cleanups (dead `clearWorld` loop, border int overflow, deprecated
`getDescription()`, uncleared static `instance`, unsynchronized manager maps). Bugs #6/#7/#10 disappear
with the permission cut; #13/#14 are covered by the sticky fix + registry.

**Graduated out of M1:** deeper **async/perf** work (#4). Bukkit requires world create/load on the main
thread, so M1 only moves the **folder-delete file I/O** off-thread and **warns on main-thread stalls**;
any broader perf pass becomes its own future fix ticket (outside this overhaul's four milestones — no
open *decision*, it's execution).

### Part C — doc reconciliation

README / CHANGELOG / `config.yml` are reconciled to the true surface **as part of M1**: supported types
`NORMAL` + `SKYBLOCK_CLASSIC` (#02), documented sticky-logout, **removed** permission commands, world
difficulty renamed, `allowed-types` key removed.
