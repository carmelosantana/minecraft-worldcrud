<!-- wayfinder:map -->
# Player-Owned Skyblock — Wayfinding Map

## Destination

A **decided, milestone-split spec** for **player-owned skyblock** in WorldCRUD, handed off as
**three `/sdd` chips**. This map resolves the open *decisions*; it writes no plugin code (research
tickets that only *read* are the exception — already run, see Decisions so far). The way is clear
when both open decision tickets below are resolved and each chip has a spec sharp enough for an
`/sdd` session to build without further design.

Each chip is one `/sdd` session that **must invoke `superpowers:subagent-driven-development` by
name** plus `minecraft-plugin-dev`, and **branch off the latest `main`** at build time (≥ `v1.3.1`,
which carries the creative-world fall-death patch) — fork from **local `main`**, not `origin/main`.

**The three chips (dependency-ordered):**

- **Chip 0 — Island generator redesign (prototype-led). ✅ DECIDED.** A new **survival** aquatic-lagoon
  generator under a **new world type `SKYBLOCK_ISLAND`** (leaves `SKYBLOCK_CLASSIC` intact):
  **twin islets** sharing one lagoon, **roomier** footprint, **primary islet** kitted (tree + chest +
  spawn/home) with a **bare second islet** for expansion, gently-boosted kit, fishing/water-travel/
  aquatic-mob theme. Hard acceptance test: **water floor = 1 sand block over void, land = dirt over
  void, no stone** (the last-test bug). Spec:
  [Island generator redesign](issues/03-island-generator-redesign.md) (resolved). Feeds Chip A's
  create step.
- **Chip A — Ownership & lifecycle.** Player `/island create|delete|reset|home`, **one active island
  per user** (create **deletes** the old one, with a confirm), ownership + guest state in a **sibling
  `islands.yml`** write-through store, a **player-holdable** command/permission surface (dispatchable
  by pizza), **auto-named owner-keyed** island worlds, a `player-skyblock.enabled` toggle, and
  **load-on-demand** island worlds (auto-load OFF; loaded on visit, unloaded when empty). Islands are
  **survival, not the shared creative world** (no CREATIVE/inventory swap). **Spec = Decisions so far**
  (no open ticket) + Chip 0's generator.
- **Chip B — Invite / visit / access. ✅ DECIDED.** Native consent (copy pizza's single-winner CAS +
  ModalForm/Java-fallback seam + 60s TTL + quit cleanup — *not* dispatch), a **persistent per-island
  guest list**, **accept-once → standing guest**, **owner-online-gated** entry with **60s grace-eject**
  when the owner logs off, **admin bypass**, `/island invite|accept|decline|visit|kick` (kick = eject +
  remove), **enforcement at `WorldManager.teleportToWorld`** + menu visibility (islands hidden from the
  general list, offline owners greyed). Delete wipes the guest list; reset keeps it. Spec:
  [Invite / visit / access model](issues/04-invite-visit-access-model.md) (resolved).

## Notes

**Domain.** xpfarm.org Minecraft Paper plugin. Java 25, Paper API `26.1.2`, `api-version 26.1`. Runs
behind **Geyser + Floodgate** — Bedrock players are first-class; any consent prompt / menu must be
**Bedrock-first** (Cumulus forms) with a Java chat/chest fallback, mirroring `xpfarm-pizza`
(`~/Projects/Minecraft/Plugins/xpfarm-pizza`). Coordinates `org.xpfarm:worldcrud`, AGPL-3.0. Base:
`main` @ shipped `v1.3.1`. Builds on the M1 registry / M4 creative world / `NORMAL`+`SKYBLOCK_CLASSIC`
+`FLAT` type set — see [CONTEXT.md](../../CONTEXT.md) and the completed
[overhaul map](../worldcrud-overhaul/map.md).

**Plan, don't do.** Planning only. Tickets resolve *decisions*; implementation happens later in the
three `/sdd` chips. Do not modify `src/` while working this map. (Read-only research is the exception.)

**Skills every session should consult.** `minecraft-plugin-dev` + the `minecraft-plugin-ecosystem`
suite (Geyser/Floodgate safety, external-service contract, Maven verify, gate discipline). Decision
tickets: `mattpocock-skills:grilling` + `mattpocock-skills:domain-modeling`. The generator ticket:
`mattpocock-skills:prototype`.

**Cross-plugin facts.** `xpfarm-pizza` drives WorldCRUD by **command dispatch** (`worldcrud teleport
%world%`, run-as player-elevated); pizza exposes **no API/ServicesManager**. WorldCRUD has **no GUI
code** today — Chip B introduces its first consent GUI/Bedrock-form path. The `worldcrud` command has
no command-level permission, so subcommands self-gate; a player-facing command must default to a
**player-holdable** node to be usable + dispatchable.

**Milestone → chip handoff.** Chip 0 → Chip A → Chip B (dependency order). Chip A must not start
before Chip 0's generator exists; Chip B before Chip A's ownership/lifecycle lands.

**Glossary deferred.** `CONTEXT.md` gains player-island / island owner / guest / `islands.yml` terms
when Chips A/B resolve — not written during charting (plan, don't do).

## Decisions so far

<!-- one line per resolved decision; charting-phase scoping decisions were settled in the naming +
frontier-mapping interview and are recorded here; research tickets link to their findings -->

- [Research — WorldCRUD internals](issues/01-research-worldcrud-internals.md): no ownership/access
  concept exists today; registry is a flat name-keyed `worlds.yml`; create funnels through one
  `register()` call; **`teleportToWorld` has zero access checks** (the enforcement seam to add); menu
  filters by `worldcrud.menu.world.<world>`; player commands must use a player-holdable node.
  Findings: [research/worldcrud-internals.md](research/worldcrud-internals.md).
- [Research — pizza consent pattern](issues/02-research-pizza-consent.md): consent is in-memory,
  invitee-keyed, single-winner CAS, 60s TTL; accept teleports to inviter's *live location*, not via
  WorldCRUD; **not reusable by dispatch** (no command originates an invite; can't land on a WC world)
  → **build native, copy the pattern**. Findings:
  [research/pizza-consent-pattern.md](research/pizza-consent-pattern.md).
- **Destination shape:** a decided, **milestone-split spec** → **three `/sdd` chips**
  (prototype → lifecycle → visit), planning-only.
- **World model:** **world-per-player**, **survival** (not the shared creative world) — reuses the
  existing whole-world skyblock machinery; only new concept is ownership. Plots ruled out (see Out of
  scope).
- **Feature scope IN:** create · one-active-per-user · invite→accept→visit · uninvited blocked · menu
  surfacing · owner **delete/reset** own island · **kick** a visitor · **generator redesign**.
- **Owner/guest storage:** a **sibling `islands.yml`** write-through store (keyed by owner UUID;
  holds owner→world + guest list) — keeps `WorldEntry` admin-neutral; one home for island relations.
- **One-active-per-user rule:** creating while you own an island **deletes the old one after a
  confirm** (replace + delete); no archive.
- **Command surface:** a **dedicated `/island`** command (`create|delete|reset|home|invite|accept|
  visit|kick`) backed by a **player-holdable node** (e.g. `worldcrud.island`, default true),
  dispatchable by pizza.
- **Naming & config:** island worlds are **auto-named, owner-keyed** (players don't pick world
  names); a `player-skyblock.enabled` config toggle gates the whole feature.
- **Menu integration:** **dedicated island entries** ("My Island" create-if-none / teleport-if-owned;
  "Visit island…" = your guest list); player islands **hidden** from the general/admin world list.
- **Island world loading:** **load-on-demand** — island worlds register with **auto-load OFF**,
  loaded on visit, unloaded when empty (scales past N-players-in-memory-at-boot).
- **Generator identity:** a **new world type `SKYBLOCK_ISLAND`** + generator (canonical set grows to
  `NORMAL`/`SKYBLOCK_CLASSIC`/`FLAT`/`SKYBLOCK_ISLAND`); `SKYBLOCK_CLASSIC` and the admin create path
  stay intact.
- [Island generator redesign](issues/03-island-generator-redesign.md) (prototype, resolved):
  aquatic-lagoon **twin-islet** shape, **roomier** footprint, **primary islet kitted + bare second
  islet**, gently-boosted survival kit; hard rule **water = 1 sand layer over void, land = dirt over
  void, no stone**. Artifact:
  [prototype/island-explorer.PROTOTYPE.html](prototype/island-explorer.PROTOTYPE.html). Balance
  details (dimensions, lagoon depth, chest contents, turtle biome) handed to Chip 0's build.
- [Invite / visit / access model](issues/04-invite-visit-access-model.md) (grilling, resolved):
  native consent (copy pizza's pattern, not dispatch); **accept-once → standing guest** on a
  persistent per-island guest list; **owner-online-gated** entry with **60s grace-eject**; **admin
  bypass**; `invite|accept|decline|visit|kick` (kick = eject + remove); enforcement at
  `teleportToWorld` + menu visibility; delete wipes guests, reset keeps them; Cumulus form + Java
  fallback (first WorldCRUD consent GUI).

## Not yet specified

Fog toward the destination — in scope, not sharp enough to ticket yet; graduates as the two open
tickets resolve.

- **Behind Chip 0 (generator) — shape now DECIDED (twin-islet aquatic lagoon); build-time balance
  remains:** exact islet dimensions + inter-islet distance, minimum lagoon depth for aquatic spawns
  (~4 blocks target), beach/biome tagging for turtles, exact starter-chest contents. Settle inside the
  `/sdd` build, not on this map.
- **Chip B build-time UX (decisions settled; wording remains):** exact block/eject messages, config-key
  names, the grace-eject warning UX, whether the menu shows a guest-island count.
- **Chip A edges:** `/island home` target = the primary islet's spawn (from Chip 0's generator);
  behavior on owner account deletion/ban (server-ops concern, likely admin cleanup via delete).

---

**🏁 Map fully charted (2026-08-30).** Every decision ticket is resolved (research #01/#02, generator
prototype #03, invite/visit grilling #04). All three chips have build-ready specs; only build-time
balance/wording fog remains, which settles inside the `/sdd` chips. **Next step: hand the chips to
implementation**, in dependency order Chip 0 → Chip A → Chip B, each a `/sdd` session invoking
`superpowers:subagent-driven-development` + `minecraft-plugin-dev`, branched off local `main` (≥ v1.3.1).

## Out of scope

Ruled beyond this effort's destination. Never graduates; returns only as a fresh effort.

- **Plots model** — one shared world subdivided per player. World-per-player was chosen; plots are a
  net-new subsystem (allocation/boundaries/per-plot protection) and a different destination.
- **Permanent co-op build members** — trusted members who can build on your island (vs. one-time
  visits). Needs a membership + build-permission model.
- **Island upgrades / biomes / challenges** — progression systems; separate large feature set.
- **Visit history, per-island PvP/grief tuning** — not part of the core loop.
- **geobrot creative-generator wayfinder / player-owned-skyblock cross-links** — the geobrot creative
  generator is its own in-flight effort (see roadmap memory); any interaction is charted there, not
  here.
