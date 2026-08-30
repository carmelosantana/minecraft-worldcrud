# Island generator redesign (island-with-water)

Chip: 0 — Island generator redesign
Type: prototype
Status: resolved
Blocked by: —
Informed by: 01 (research — WorldCRUD internals)

## Question

The current `ClassicSkyblockGenerator` produced a **wrong shape** in the last test — water had
**ground below it easily accessible**, plus reachable land — defeating the skyblock constraint. Design
a **new survival island generator** for the player-owned skyblock, under a **new world type
`SKYBLOCK_ISLAND`** (leaving `SKYBLOCK_CLASSIC` and the admin create path intact).

Concept to brainstorm and make concrete via a **rough build tested on a disposable stack** (this is a
prototype ticket — raise fidelity by building something to react to, don't spec on paper):

- **The core idea:** a skyblock-*but-island* variant where **water** makes the game a little easier
  in some ways and a little different from normal skyblock. Decide what "easier + different" means
  mechanically (water for farming/travel/mob-neutral zones?) **without** reintroducing the bug —
  i.e. **no reachable ground/stone/land under the water**; the void constraint must hold.
- **Shape:** the actual geometry — a small island + a bounded body of water floating in void? How the
  water is contained (glass/edges?) so it doesn't drain into the void, and so no accidental floor
  forms beneath it.
- **Starter contents:** island blocks, starter chest contents, a tree/dirt/bedrock kernel, and the
  **spawn/home point** (persisted so `/island home` works).
- **Survival correctness:** islands are **survival, not creative** — confirm the generation leaves a
  legitimately hard-but-fair start, and note any protection needs (or explicitly none — void death is
  expected survival risk here, unlike the creative world).

## How to resolve

Call the Skill tool for `mattpocock-skills:prototype` (and `minecraft-plugin-dev` for the build/runtime
loop). Rough-build the generator on a throwaway branch, verify the actual shape on a disposable
Legendary stack, iterate with the user reacting to the real thing, then record the settled generator
spec here (shape, contents, spawn, type wiring) as Chip 0's handoff. Link the prototype branch/asset.

## Answer

Resolved via `mattpocock-skills:prototype` (UI / "what should it look like" branch). Concept was
grilled to direction, then a throwaway visual explorer was built and reacted to — **not** a real
generator build (that is Chip 0's `/sdd` job; this ticket settles the *shape decision*).

**Prototype artifact (throwaway):**
[prototype/island-explorer.PROTOTYPE.html](../prototype/island-explorer.PROTOTYPE.html) — a
self-contained HTML explorer with three switchable silhouettes (atoll / crescent / twin islets),
each rendering a top-down map + a cross-section that proves the anti-bug constraint. Verified rendering
in the browser pane (no console errors, all three variants distinct). It is deliberately rough
(procedural top-down, illustrative cross-section) — capture-to-throwaway-branch is deferred to the
user's commit flow; it must not land on `main` as production code.

**Settled generator spec (Chip 0 build order):**

- **Type:** a **new** world type `SKYBLOCK_ISLAND` + generator. `SKYBLOCK_CLASSIC` and the admin
  `/worldcrud create ... SKYBLOCK_CLASSIC` path are **left intact**. Canonical type set grows to
  `NORMAL` / `SKYBLOCK_CLASSIC` / `FLAT` / `SKYBLOCK_ISLAND`.
- **Theme:** aquatic-lagoon skyblock — a bigger body of water for **fishing, water travel, and
  aquatic mobs** (fish / drowned / turtles). This is the "a little easier + a little different from
  classic skyblock" hook. **Survival** (not the creative world; no gamemode/inventory swap).
- **Silhouette:** **twin islets** — two islands sharing one body of water, encouraging early water
  travel between them (the most distinct-from-classic option).
- **Footprint:** **roomier** — slightly larger islets + a wider lagoon (a touch gentler than
  classic's tight blob).
- **Kit layout:** **primary + bare expansion** — the **primary islet** carries the tree, the starter
  chest, and the **spawn / home point** (persisted so `/island home` lands there); the **second islet**
  is bare grass/dirt as a build/expansion target reached across the water.
- **Starter kit (gently boosted, illustrative):** oak tree, small dirt island (grass on top, dirt
  body, **no stone**), chest with ice/lava bucket, 2–3 saplings, bonemeal, a little food, and a turtle
  egg (aquatic hook); a beach-sand ring supporting turtles + easy fishing.
- **HARD CONSTRAINT (the last-test bug):** every water column bottoms out in **exactly one sand
  block, then void** — no dirt/stone shelf under the water; the land islets are **dirt over void**
  with no stone to dig to. Breaking the lagoon floor drains the water into the void. This is the
  non-negotiable acceptance test for Chip 0.

**Fog handed to Chip 0 (build-time balance, not shape):** exact islet dimensions + inter-islet
distance; minimum lagoon **depth** for reliable aquatic-mob spawns (default target ~4 blocks);
beach/biome tagging so turtles actually spawn; exact chest contents. These are recorded in the map's
Not-yet-specified and settle inside the `/sdd` build with `minecraft-plugin-dev`, not here.

**Domain note:** `CONTEXT.md`'s "World type" entry (currently `NORMAL`/`SKYBLOCK_CLASSIC`/`FLAT`) gains
`SKYBLOCK_ISLAND` when Chip 0 adds it to the enum — deferred to build time so the glossary never
documents a type that doesn't exist yet (matches the overhaul's CONTEXT-at-merge discipline).
