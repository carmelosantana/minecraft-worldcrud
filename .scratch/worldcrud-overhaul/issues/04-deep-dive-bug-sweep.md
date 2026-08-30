# Deep-dive bug sweep (correctness audit)

Milestone: M1 — World persistence & deep-dive cleanup
Type: research
Status: resolved
Blocked by: —

## Question

The user asked for a deep dive to find bugs from the plugin's older-Geyser-era development, beyond
the already-known persistence bug (#01). Systematically read all source and enumerate correctness
bugs, Geyser/Floodgate-era pitfalls, and risky patterns.

Focus areas (non-exhaustive):

- `WorldManager.java` — folder deletion (`deleteWorldFolder` ignores `File.delete()` return values;
  partial-delete leaving a corrupt folder), `renameWorld` (unload `true` saves then `renameTo`
  across filesystems can fail silently), border math, reset = delete+recreate data loss, thread
  safety of the world maps.
- `WorldCRUDCommand.java` (1,284 lines) — arg parsing, permission checks per subcommand, async vs.
  main-thread world ops, Bedrock/Floodgate name handling (the `.` prefix issue fixed in 1.1.2 —
  are there other lookups still broken?), tab-completion.
- `PlayerLookup`, `PlayerDataManager`, `PermissionHandler`, `PlayerEventListener` — null handling,
  data races, save/load correctness, what happens for Bedrock/Floodgate players.
- `WorldCRUDPlugin` lifecycle — `onDisable` save ordering, config reload correctness.
- Geyser-era assumptions: anything that assumed an older Paper/Geyser/Floodgate API or version.

Deliverable: findings written to `.scratch/worldcrud-overhaul/research/04-bug-sweep.md`, each bug
with file:line, a concrete failure scenario, severity, and whether it belongs in M1 or graduates to
another milestone / its own fix ticket. Read-only — do not modify source.

## Answer

Full findings (15+ ranked, with file:line + failure scenarios): [research/04-bug-sweep.md](../research/04-bug-sweep.md).
Headlines:

**HIGH**
- `deleteWorldFolder` ignores every `File.delete()` result → a locked region file leaves a corrupt
  half-deleted folder while maps are cleaned only on the success path (state goes inconsistent).
- `renameWorld` uses `File.renameTo` (fails silently across filesystems — real in the Dockerized
  stack) **and never reloads the world**, yet reports success → world offline.
- `resetWorld` = delete+recreate silently drops border/spawn/gamerules, downgrades skyblock→NORMAL,
  unrecoverable if recreate fails.
- MED-HIGH: heavy create/delete/reset run on the **main thread** → multi-second freezes / watchdog
  crash risk.

**MED**: `WorldInfo` border threshold trips on the vanilla default (reports a bogus ~30M border on
every normal world); `PermissionHandler.hasPermission` grants full admin to any non-Player (RCON /
command blocks can `delete`/`reset`); attachment leak; `loadWorld` records no type (info=UNKNOWN,
reset degrades); `handleSetGameMode` reports success but sets nothing; transient permissions report
success; `createWorld` adopts a pre-existing folder under the wrong type.

**LOW**: dead `clearWorld` loop, border int overflow, no-op `setBiome`, deprecated
`getDescription()`, uncleared static `instance`, permission-blind tab completion, unsynchronized
manager maps.

**Geyser/Floodgate:** the 1.1.2 `.`-prefix fix looks complete — all player-target commands route
through `PlayerLookup`, no stray `Bukkit.getPlayer`, no removed-API dependence. Only smell:
deprecated `getDescription()`.

Facts gathered → resolved. The disposition/scoping *decision* (which bugs are M1 vs. graduate)
graduated to [#10](10-m1-scope-and-subsystem-disposition.md).
