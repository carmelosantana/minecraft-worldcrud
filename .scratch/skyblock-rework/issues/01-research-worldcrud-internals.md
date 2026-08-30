# Research — WorldCRUD internals for player-owned skyblock

Type: research
Status: resolved
Blocked by: —

## Question

Map how WorldCRUD works TODAY in the areas a player-owned skyblock would touch, so decisions can be
grilled against facts: the world registry & persistence + `WorldEntry` fields, the skyblock creation
path, the command & permission surface, teleport / world-entry gating, menu visibility logic,
cross-plugin dispatch, and config conventions. Surface concrete hook points for owner-tracking,
one-per-user enforcement, player-create, and invite-gated access.

## Answer

Resolved by read-only research subagent. Full findings:
[research/worldcrud-internals.md](../research/worldcrud-internals.md). Key facts:

- **No ownership/access concept exists.** `WorldEntry` has 8 fields (name, type, environment,
  generator, borderRadius, spawn, difficulty, autoLoad) — no owner/UUID. Grep for
  owner/invite/whitelist/access/consent = zero domain hits.
- **Registry = single source of truth:** flat, **name-keyed** `worlds.yml`, rewritten write-through
  on every mutation. Uniqueness is name-only.
- **Create seam is one point:** `WorldManager.createWorld` → one `registry.register(new
  WorldEntry(...))` (~`WorldManager.java:168`). `SKYBLOCK_CLASSIC` → `ClassicSkyblockGenerator`
  (L-island at (8,100,8) + starter chest; sets live world spawn, not a persisted override).
- **No access control on entry:** `WorldManager.teleportToWorld` (~`:430`) has zero owner/allow-list/
  consent checks — **this is the enforcement seam to add**. The only per-world gate is
  `worldcrud.menu.world.<world>`, a menu *visibility* filter, not a teleport gate.
- **Permissions/dispatch:** `create` + most subcommands are admin-only (`worldcrud.admin`). The
  `worldcrud` command has no command-level permission, so subcommands self-gate — a player-facing
  island command **must default to a player-holdable node** to be usable + dispatchable by pizza.
- **Config precedent:** `creative-world.{enabled,name,icon}` is the single-world-feature-toggle model;
  no max-per-player/limit key exists.
- **Hook points:** owner/guest → sibling store (chosen: `islands.yml`); one-per-user → new handler
  querying the store/registry; player-create → new `/island` subcommand + `plugin.yml` node;
  invite-gated access → add at `teleportToWorld` + `MenuService.buildEntries`.
