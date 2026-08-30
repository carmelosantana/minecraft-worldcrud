# Invite / visit / access model

Chip: B — Invite / visit / access
Type: grilling
Status: resolved
Blocked by: —
Informed by: 02 (research — pizza consent), 01 (research — WorldCRUD internals)

## Question

Design the consent-gated visit mechanic for player-owned islands. Settled inputs: **build native**
(pizza consent is not reusable by dispatch — copy its single-winner CAS + Accept/Decline seam +
Bedrock form + quit cleanup); a **persistent guest list** per island in `islands.yml`; entry gated to
**when the owner is online** (the nuance the user wants to brainstorm further); enforcement at the
missing seam `WorldManager.teleportToWorld` + menu visibility; dedicated island menu entries.

Open decisions to resolve:

- **Invite lifecycle.** `/island invite <player>` → invitee gets a Bedrock-form / chat Accept-Decline
  → on accept, invitee **joins the standing guest list** (can revisit). Confirm the exact states, TTL
  (pizza's is 60s), supersede/one-pending rules, and the single-winner settle.
- **Online-gating.** Guests may enter **only while the owner is online**. Decide: what a guest sees
  when they try to visit an offline owner's island; whether the "My guest islands" menu entry greys
  out offline owners; and **what happens to a guest already on an island when the owner logs off** —
  eject to spawn immediately, grace period, or allowed to stay until they leave?
- **Access enforcement.** The rule set at `teleportToWorld` + `MenuService.buildEntries`: owner always
  allowed; guests allowed when owner online; everyone else blocked (with what message). **Admin
  bypass** of the gate — yes/no. How islands are hidden from the general world list.
- **Revoke / kick.** `/island kick <player>` (eject a present visitor) and revoke-from-guest-list
  semantics; whether kick also removes from the guest list or just ejects for now.
- **Persistence edges.** Whether guest state survives island **reset** vs **delete** (cross-ref Chip
  A's replace-deletes-old rule); cleanup of guest entries when an island is deleted.
- **Bedrock-first surface.** This is WorldCRUD's **first consent GUI** — mirror pizza's Cumulus form
  (Floodgate) + Java chat fallback; keep Cumulus types out of shared signatures (softdep isolation).

## How to resolve

Call the Skill tool twice for `mattpocock-skills:grilling` + `mattpocock-skills:domain-modeling`
(and consult `minecraft-plugin-dev` for the Geyser/Floodgate consent surface). Grill the open
decisions to a sharp spec, update `CONTEXT.md` with the guest / online-gating / island-invite terms
as they crystallize, then record the settled model here as Chip B's handoff.

## Answer

Resolved via `mattpocock-skills:grilling` + `domain-modeling` (two rounds). **Model: native consent
in WorldCRUD**, copying pizza's *pattern* (not its API — dispatch-reuse ruled out in research #02).
Chip B build spec:

**Data (in Chip A's `islands.yml` sibling store).** Each island record holds the **owner UUID** + a
**persistent guest list** (set of UUIDs). Guest list is **per-island, uncapped**; a player may be a
guest on multiple islands.

**Invite lifecycle (copy pizza's `PendingInvite`):**
- `/island invite <player>` — **owner only; invitee must be online** (they must see + answer the
  prompt). One **pending invite per invitee**, a new invite **supersedes** the old, **60s TTL**
  (config `player-skyblock.invite-timeout`), all outcomes funnel through one **single-winner
  `AtomicBoolean` CAS** settle; `forget()` on quit.
- Prompt surface (WorldCRUD's **first consent GUI**): Bedrock/Floodgate → **Cumulus ModalForm**
  (Accept/Decline); Java → chat line + **`/island accept` / `/island decline`** (zero-arg, resolve
  the caller's own pending). Copy pizza's `BedrockBridge` softdep isolation — **no Cumulus types in
  shared signatures**.
- On **accept:** invitee joins the island's **standing guest list** (persisted) and is teleported in
  (owner is online at invite time). On **decline / timeout / superseded:** no list change.

**Standing access (accept-once → standing guest):**
- Revisits need **no new consent**. `/island visit <owner>` or the menu "Visit island…" entry is
  allowed iff caller is **on that island's guest list** (or owner/admin) **and the owner is online**.
- **Online-gating:** guests may enter only while the owner is online. Owner logs off while a guest is
  present → **60s grace warning, then eject the guest to main spawn** (config grace length, default
  60s). The owner always enters their own island; **`worldcrud.admin` bypasses the invite + online
  gate** (moderation/support).

**Access enforcement (the missing seam, research #01):**
- Enforce at **`WorldManager.teleportToWorld`** (zero checks today): if the target is a player island,
  allow only owner · guest-when-owner-online · admin; else block with a clear message (`"<owner> is
  offline"` / `"you're not invited"`).
- **Menu visibility (`MenuService.buildEntries`):** player islands **hidden** from the general world
  list; surfaced only via the dedicated island entries; guest-visible islands filtered by guest list +
  owner-online (offline-owner islands **greyed out** with a message on attempt).

**Kick:** `/island kick <player>` (owner/admin) — **ejects if present** (teleport to main spawn) **and
removes from the guest list** (must be re-invited). One command, "get out and don't come back".

**Persistence edges:** guest list survives **reset** (same island, terrain regenerated). **Delete**
wipes island + ownership + guest list and frees the one-per-user slot (cleans up all guest entries).

**Commands (extend Chip A's `/island`, node `worldcrud.island`, default true, pizza-dispatchable):**
`invite <player>` · `accept` · `decline` · `visit <owner>` · `kick <player>`.

**Copy from pizza (pattern, not API):** `PendingInvite` single-winner CAS settle · invitee-keyed
pending map · 60s timeout task · `forget()` on quit · ModalForm consent seam + Java fallback.

**Glossary terms to lift into `CONTEXT.md` at Chip B build time** (deferred, per map discipline):
player island · island owner · guest / guest list · island invite · online-gated access · grace-eject.

**Fog handed to Chip B build (wording/UX, not decisions):** exact block/eject messages; config-key
names; the grace-eject warning UX; whether to show a guest-island count in the menu.
