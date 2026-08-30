# Native world-jump menu design (Bedrock-first)

Milestone: M4 — Creative world + native world-jump menu
Type: prototype
Status: resolved
Blocked by: 01, 07

## Question

Players should jump world to world **without commands**. Decision: a **native WorldCRUD menu**
(the user chose native over reusing pizza). Context: WorldCRUD has **no GUI code today**;
`xpfarm-pizza` is Bedrock-first (Cumulus forms via Floodgate) with a Java chest fallback, exposes
**no API** to reuse, and already teleports via `worldcrud teleport %world%`. So "native" means
building a menu surface from scratch, and it should be Bedrock-first to serve Geyser players.

Prototype/decide:

- **Rendering.** Bedrock Cumulus form + Java chest fallback (mirror pizza's `MenuRenderer` split)?
  Build fresh, or extract pizza's `render/` + `menu/` packages into a shared library both plugins
  depend on? (No shared module exists today — weigh the coupling.)
- **Menu content & source.** Which worlds appear (all registry worlds from #01? a curated list?),
  ordering, icons, per-world visibility via permissions.
- **"No commands" wiring.** Does a button teleport directly via Bukkit, or internally dispatch
  `worldcrud teleport`? Interaction with gamemode enforcement for the creative world (#07).
- **Entry point.** How does a player open it without a command — item, compass, join hook, or is a
  single `/worlds`-style command acceptable as the opener while buttons do the rest?
- **Overlap with pizza.** Pizza can already list "travel to world" buttons via config. Confirm the
  native menu isn't just duplicating that, or scope how they coexist.

Blocked by #01 (needs the reliable, restart-surviving world list) and informed by #07 (the creative
world is a menu destination and needs gamemode handling). Use `mattpocock-skills:prototype` to make a
cheap concrete artifact (form layout / chest layout) to react to.

## Answer

Resolved via grilling. **Last ticket — the map is now fully charted.** The native world-jump menu:

- **Rendering — build fresh, Bedrock-first.** worldcrud gets its own lean renderer: a **Cumulus form**
  for Bedrock/Geyser players and a **Java chest** fallback (conceptually mirroring pizza's
  `MenuRenderer` split, but its own code — no shared library, no coupling). Adds Cumulus + Floodgate as
  **soft** dependencies; when Floodgate is absent, everyone gets the chest menu.
- **Content — accessible managed worlds.** Auto-populate from the M1 registry: show managed worlds,
  **excluding `_nether`/`_the_end` dimension children**, filtered by per-world teleport permission, each
  with a per-world **menu-visibility flag + icon** (stored alongside the registry/config). The creative
  world (#07) appears here. Default order alphabetical, config can reorder.
- **Entry point — join item + open-command.** Players get a menu-opener **item** (default a compass,
  configurable) on join that opens the menu on use — pure no-command for players. Also expose a
  **`/worldcrud menu`** command so pizza (or anything) can open it via a dispatched button. The join
  item mirrors pizza's kid-safe pattern: locked to a slot, non-droppable, clicks cancelled.
- **Teleport wiring — direct in-process.** A button calls worldcrud's own teleport directly; the
  world-change listener from #07 auto-applies the creative gamemode + inventory swap. No command
  round-trip, no dependence on command-permission checks.
- **Pizza coexistence:** pizza's existing config-driven "travel to world" buttons still work (they
  dispatch `worldcrud teleport`); worldcrud's native menu is an *additional* surface, and pizza can
  also open it via `/worldcrud menu`. Not a duplication to remove — two entry points into the same
  teleport.

### Prototype — chest fallback layout (Java)

```
  ┌───────────────────────────────────────────────┐
  │            WorldCRUD · Choose a World           │   ← inventory title
  ├───┬───┬───┬───┬───┬───┬───┬───┬───┤
  │ 🌍│ 🏝│ 🎨│   │   │   │   │   │   │   row 1: worlds (icon = per-world)
  │spawn│sky│crea│   │   │   │   │   │   │        label = world name
  ├───┼───┼───┼───┼───┼───┼───┼───┼───┤        lore  = type · players online
  │   │   │   │   │   │   │   │   │   │   row 2: overflow / paged
  ├───┼───┼───┼───┼───┼───┼───┼───┼───┤
  │   │   │   │   │ ◀ │ ✖ │ ▶ │   │   │   row 3: prev · close · next
  └───┴───┴───┴───┴───┴───┴───┴───┴───┘
   click a world → teleport (creative swap auto-applied) → close
```

### Prototype — Cumulus form (Bedrock)

```
   ╔══════════════════════════╗
   ║  Choose a World          ║   SimpleForm, title
   ╟──────────────────────────╢
   ║ [🌍]  Spawn              ║   one button per accessible world,
   ║ [🏝]  Skyblock           ║   button image = per-world icon,
   ║ [🎨]  Creative           ║   text = world name (+ player count)
   ║ …                        ║
   ╚══════════════════════════╝
   tap a world → teleport (creative swap auto-applied)
```

**M4 spec complete** (creative world #07 + this menu). Build on M1 code (registry, `WorldTypes`,
`PlayerEventListener`) — spin M4's chip off M1's branch / merged `main`.
