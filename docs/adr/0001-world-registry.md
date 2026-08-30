# 0001 — Persistent world registry managing all worlds

Status: Accepted (2026-08-29)
Context effort: [.scratch/worldcrud-overhaul/map.md](../../.scratch/worldcrud-overhaul/map.md),
ticket `01-world-registry-startup-autoload` under `.scratch/worldcrud-overhaul/issues/`

## Context

WorldCRUD tracked its worlds only in memory (`managedWorlds`/`worldTypeMap` in `WorldManager`), and
`loadExistingWorlds()` read only `Bukkit.getWorlds()`. Paper auto-loads only the core worlds at boot,
so runtime-created worlds — whose folders exist on disk — were never re-loaded after a restart. They
vanished from `/worldcrud list` and teleport until an admin "recreated" them (which reloaded the
folder). This is the plugin's headline bug and the foundation for the Reconnect feature and the
world-jump menu, both of which need a reliable, restart-surviving world list.

## Decision

Introduce a persistent **world registry** in `worlds.yml` as the source of truth, and:

1. **Manage all worlds, including the vanilla main/nether/end**, in one unified registry — rather than
   only plugin-created worlds.
2. **Protect core worlds**: registered and border/spawn-manageable, but `delete`/`unload`/`rename`/
   `reset` are refused and they always auto-load.
3. **Adopt** every on-disk world folder into the registry on first boot (migration for existing
   worlds).
4. **Auto-load synchronously in `onEnable`**, reattaching persisted generators, skipping
   already-loaded worlds, flagging missing folders for Reconnect, and never failing enable.
5. Persist **write-through** on every mutation (plus a safety save on disable).

Persisted fields: name, type, environment, generator id, border radius, spawn override, auto-load.

## Alternatives considered

- **Only manage plugin-created worlds** (leave core worlds to Bukkit). Cleaner ownership boundary and
  was the initial choice, but rejected in favour of a single complete list the operator can reason
  about; the safety concern it raised is handled by the core-world guardrails instead.
- **Persist on disable only** — simplest, but a crash loses every change since boot (the exact defect
  found in `PlayerDataManager`). Rejected for write-through.
- **Lazy / async load** — cheaper boot, but worlds are absent from `/list` at startup, partially
  reproducing the very bug this fixes. Rejected.

## Consequences

- The plugin now co-owns Bukkit's core worlds; all destructive commands must special-case them, and
  boot must not double-load worlds Bukkit already loaded.
- `worlds.yml` becomes a migration-sensitive file; rename/delete/reset must keep it in sync (they did
  not before).
- Enables M2 Reconnect (missing/orphaned worlds, type/generator correction) and M4's world list.
- Write-through adds a small disk write per mutation — negligible at this scale, worth the crash
  safety.
