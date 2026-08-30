# Buildpaste go/no-go & approach decision

Milestone: M3 — Buildpaste support
Type: grilling
Status: resolved (decision: DROP — M3 ruled out of scope)
Blocked by: —

## Question

Graduated from the fog once the legality research ([#06](06-buildpaste-legality.md)) landed. This is
the HITL risk call the research explicitly deferred to you. Nothing found *permits* programmatic
access; BuildPaste's Terms (German law, all IP reserved) prohibit scraping and security
circumvention, and the official plugin is closed-source All-Rights-Reserved with no public API.

Decide the M3 direction. The options, by risk:

1. **Coexist / defer to the official plugin (LOW risk).** WorldCRUD adds no pasting of its own — it
   provides the guardrails you wanted ("trusted players, guarded": permission node, per-world paste
   allowlist / designated paste worlds, size/cooldown limits) and drives the official BuildPaste
   plugin's `/paste` + `/undopaste` via command dispatch (the pattern pizza already uses on
   WorldCRUD). Costs: a runtime dependency on a closed third-party plugin; must not re-serve or cache
   its build content.
2. **Email BuildPaste for explicit permission / an official API before building (LOW–MED).** Pauses
   M3 on an external reply (support@buildpaste.net / Discord). Could unlock a sanctioned direct
   integration.
3. **Schematic + FAWE pipeline, buildpaste-agnostic (LOW on the BuildPaste axis).** WorldCRUD pastes
   user-supplied `.schem`/`.litematic` files via WorldEdit/FAWE with undo — no BuildPaste calls at
   all. Users bring their own schematics (incl. ones the official BuildPaste tool exported). Sidesteps
   the ToS entirely but drops the "browse buildpaste's library" UX and adds a FAWE dependency.
4. **Direct reverse-engineered endpoints (MED–HIGH, not recommended).** Fragile + legally unvetted
   under German jurisdiction.

Sub-decisions that follow from the choice (currently fog under this ticket):
- If (1): which official-plugin commands to wrap, how to detect it's installed, degrade-if-absent.
- If (3): FAWE hard dependency acceptable for the ecosystem? undo model (FAWE `EditSession.undo` vs.
  self-managed changeset)? how users get schematics into the server?
- Guardrails common to all paste-capable options: permission node, per-world allowlist, size caps,
  cooldowns, undo scope (last paste vs. history).
- A separate content-reuse/IP call if WorldCRUD would ever cache or surface BuildPaste build content.

Once the direction is set, the remaining sub-decisions graduate into the M3 spec for its `/sdd` chip.

## Answer

**Decision: drop BuildPaste support entirely. Milestone M3 is ruled out of scope.**

Given the legal picture surfaced by #06 — BuildPaste's Terms prohibit scraping/security-circumvention
(German jurisdiction, all IP reserved), the official plugin is closed/ARR, and there is no public API
— plus the undo/guardrail complexity of any self-built paste engine, the user decided the feature is
not worth supporting. Permission outreach to BuildPaste is **not** pursued either.

No interim engine (FAWE/schematic, coexist, or direct endpoints) is chosen because none is built:
M3 does not happen. This is a scope reduction, not a route step — M3 moves to the map's **Out of
scope** section and does not appear in Decisions-so-far. The legality research (#06) remains on file
as a record. If BuildPaste is ever revisited it returns as a **fresh effort**, not a resumption.
