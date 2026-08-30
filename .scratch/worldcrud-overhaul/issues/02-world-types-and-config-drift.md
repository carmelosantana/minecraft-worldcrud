# Supported world types & config/enum/README drift

Milestone: M1 — World persistence & deep-dive cleanup
Type: grilling
Status: resolved
Blocked by: —

## Question

There is confirmed drift between what the code supports, what the config offers, and what the docs
claim:

- `WorldTypes` enum = `NORMAL`, `SKYBLOCK_CLASSIC` only (`WorldTypes.java`).
- `config.yml` `allowed-types` = `NORMAL, FLAT, ISLAND, VOID` — three of which **have no enum
  value** and one real type (`SKYBLOCK_CLASSIC`) is **absent**. `WorldTypes.fromString` silently
  falls back to `NORMAL` for anything unknown, so `FLAT`/`ISLAND`/`VOID` requests silently create a
  NORMAL world.
- `README.md` claims "Only the NORMAL type is now supported" and that FLAT/ISLAND/VOID were removed
  "for stability" — yet `SKYBLOCK_CLASSIC` and two skyblock generators exist in the source.

Decide the **canonical set of supported world types going forward**, which drives both the config
reconciliation and M4 (the "simple creative world" in #07 likely wants a FLAT-like or VOID-like
generator — resolve whether that resurrects a removed type or is a new one).

- Which types are real and supported: `NORMAL`, `SKYBLOCK_CLASSIC`, and…? Does the creative world
  (#07) need `FLAT`/`VOID` back, or is it a NORMAL world with rules?
- Fix `config.yml allowed-types` to match the enum (and validate on load rather than silently
  coercing to NORMAL).
- Reconcile `README.md` / `CHANGELOG.md` with reality (this pairs with the broader doc
  reconciliation in the fog, once #03 lands).
- Should `fromString` reject unknown types loudly (fail the command with a clear message) instead of
  silently defaulting to NORMAL?

## Answer

Resolved via grilling.

- **Canonical type set: `NORMAL` + `SKYBLOCK_CLASSIC` only.** `FLAT`/`ISLAND`/`VOID` are purged
  entirely (they have no code). `SKYBLOCK_CLASSIC` is kept as a **supported, public** type — this
  settles the skyblock keep/cut question, so #10 only needs to decide the empty `setBiome` generator
  stub and how deeply to document skyblock, not whether it survives. Any creative FLAT/VOID-style type
  is deferred to the creative-world ticket (#07), which adds at most one new type if it needs one.
- **Unknown type → reject loudly.** `/worldcrud create <name> <badtype>` fails with a clear message
  listing the valid types; no silent NORMAL fallback. Defaulting is kept **only** for a genuinely
  absent type arg (`/create <name>` → NORMAL). So `WorldTypes.fromString`'s silent-coerce behaviour is
  replaced by an explicit "valid | invalid | absent" distinction at the command layer.
- **`config.yml allowed-types` is removed.** The `WorldTypes` enum is the single source of truth
  (`getValidTypes()` already derives from it). Existing configs that still carry the key are ignored
  on load (no migration needed; optionally stripped on rewrite).
- **Doc reconciliation (execution, folds into M1 / #10 Part C):** `README.md` and `CHANGELOG.md` are
  corrected to reflect the true supported set — NORMAL **and** SKYBLOCK_CLASSIC — dropping the false
  "NORMAL only / FLAT-ISLAND-VOID removed" framing and documenting skyblock creation.
