# Creative world definition

Milestone: M4 — Creative world + native world-jump menu
Type: grilling
Status: resolved
Blocked by: —

## Question

Define what "a simple creative world" means for WorldCRUD, so M1's type decision (#02) and M4's menu
(#08) can account for it.

- **Generator/type.** Flat (superflat), void, or NORMAL terrain? (This may resurrect a removed type
  — coordinate with #02.)
- **One shared creative world vs. per-player plots?** ("simple" suggests one shared world; confirm.)
- **Gamemode enforcement.** Force CREATIVE on entering and restore the previous gamemode on leaving?
  How is that enforced (listener on world change) and does it respect Bedrock/Floodgate players?
- **Protection/rules.** Is any grief protection, build area, border, or per-player inventory
  separation needed, or is it deliberately open/simple?
- **Provisioning.** Is the creative world auto-created on first enable and registered (via #01), or
  created on demand?
- **Interaction with sticky-logout / player data** (see #03) — should the creative world opt out of
  sticky-logout?

Independent of #08's menu design, but its answers feed the menu's content and the gamemode-switch
wiring.

## Answer

Resolved via grilling. **Unblocks the native menu (#08).** The creative world is:

- **Type: superflat (FLAT).** Adds a **real FLAT generator/type** to `WorldTypes`. Note this is the
  type #02 reserved for here — M1 removed the *fake* FLAT (the old silent-fallback-to-NORMAL);
  **M4 adds a genuine superflat generator**, so the canonical type set becomes NORMAL, SKYBLOCK_CLASSIC,
  FLAT.
- **One shared creative world** (not per-player plots — plots would be a separate, bigger effort).
- **Gamemode: force CREATIVE on entry, restore the player's prior gamemode on exit.** Store the prior
  gamemode, set CREATIVE when entering the creative world, restore on leaving. Server-side, so it works
  for Bedrock + Java. Implemented on the world-change path (extends the same `PlayerEventListener`
  M1 touched for sticky-logout).
- **Provisioning: auto-create on first enable + register** in the M1 registry, so it persists and
  auto-loads like any managed world. Zero-setup.
- **Inventory: separate creative inventory.** The creative world has its own inventory — entering
  swaps to the creative inventory, leaving restores the survival inventory. Prevents creative-spawned
  items leaking into survival (dupe/economy break). This is a **new per-world-inventory subsystem**
  (sizeable — the biggest single piece of M4's non-menu work).
- **Environment: calm builder defaults.** No hostile mobs, no PvP, no explosions/fire spread, always
  day + clear weather; open building (trust-based, no per-player build protection). Suits a simple
  shared space for younger players.
- **Sticky-logout: creative opts out.** A player who logs out in creative returns to the main
  world/hub on next login, not back into creative (matches the commented `creative_world: enabled:
  false` example already in `config.yml`).

**Sequencing:** M4 builds on M1 code (registry, `WorldTypes`, `PlayerEventListener`), so spin M4's
chip off M1's branch / merged `main`, not a stale `main`.
