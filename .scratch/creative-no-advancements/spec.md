# Spec — Disable achievements (advancements) in the creative world

Status: ready for /sdd
Target: WorldCRUD **v1.3.2** (creative-world hardening patch, sibling to the 1.3.1 fall-death fix)
Skill requirement: implement via the FULL `superpowers:subagent-driven-development` skill (invoked by
name) + `superpowers:test-driven-development` + `minecraft-plugin-dev` / `minecraft-plugin-ecosystem`.
(`/sdd` may be unavailable — use the underlying skill directly.)

## Problem

WorldCRUD's shared creative world forces CREATIVE gamemode. Players can trivially complete
advancements there (flight, easy access to any block/item) and carry them back to survival — an easy
way to cheat the achievement system.

## Decisions (locked)

- **Suppress achievements, keep recipes.** Revoke any advancement a player *completes while in a
  creative-managed world*, **except recipe advancements** (so the recipe book keeps working in
  creative).
- **Prevent-new-only.** No retroactive stripping of already-granted advancements; no admin reset
  command in this scope.
- **Key on the creative-managed world**, not gamemode generally. Suppression applies while the player
  is in a world WorldCRUD manages as creative (the shared creative world; and, later, the geobrot
  creative world once it exists). An op who `/gamemode creative`s in a survival world is out of scope
  here — note it as a possible future extension, don't build it.

## Approach

- Add a listener on **`PlayerAdvancementDoneEvent`** (fired when a player completes an advancement).
- In the handler:
  1. If the player's current world is **not** a creative-managed world → do nothing.
  2. If the advancement is a **recipe advancement** (`advancement.getKey().getKey()` starts with
     `recipes/`) → do nothing (keep it).
  3. Otherwise **revoke** the advancement: for each awarded criterion in
     `player.getAdvancementProgress(advancement).getAwardedCriteria()`, call
     `progress.revokeCriteria(criterion)`, so the advancement returns to incomplete and does not
     stick.
- Determine "creative-managed world" via the existing `CreativeWorldService` / `WorldRegistry` (the
  creative world the plugin auto-creates). Do not hardcode a world name — ask the registry/service.
- Keep it self-contained (its own small listener class, e.g. `CreativeAdvancementListener`), mirroring
  the existing `CreativeWorldListener`.

## Scope boundaries

- Do not touch survival advancements or advancements earned outside creative-managed worlds.
- Do not revoke recipe advancements (recipe book must keep working).
- No retroactive cleanup, no admin reset command.
- Do not regress the existing creative gamemode/inventory swap, calm-env, sticky opt-out, or the
  1.3.1 void/fall protection.

## Test plan

- **Unit (pure where possible):** the decision predicate — given (world is creative-managed?,
  advancement key), returns revoke / keep. Table-driven: creative world + `story/mine_stone` → revoke;
  creative world + `recipes/misc/...` → keep; survival world + anything → keep.
- **Gate-7a runtime (Legendary stack):** clean enable; verify the listener is registered and no
  WorldCRUD SEVERE. The actual grant-then-revoke needs a real client (a player completing an
  advancement in the creative world) — record that as a **gate-12 play-test obligation**; the
  predicate + revoke wiring are unit-tested.

## Sequencing (IMPORTANT — avoid the M2/M4 collision)

This touches the same creative-world code area as the **1.3.1 fall-death fix**, which is currently
building. **Do not** branch this as a sibling off the same base — that reproduces the M2/M4
version-collision + merge-conflict problem. Instead spin this chip **after 1.3.1 lands**, branching off
the updated `main` (which will include 1.3.1), and release it as **1.3.2**. Alternatively, if the
fall-death chip is still early, it could absorb this scope — but by default keep them sequential.
