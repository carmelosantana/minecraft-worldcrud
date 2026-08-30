# xpfarm-pizza consent / pending-invite / Accept–Decline flow — reference pattern

READ-ONLY research. Source read from `/home/carmelo/Projects/Minecraft/Plugins/xpfarm-pizza`.
Goal: document pizza's consent flow so a planning session can decide reuse-by-dispatch vs. native
build for an **invite-gated skyblock visit** in WorldCRUD (A invites B; B must accept before being
teleported; uninvited players cannot visit).

Package under study: `src/main/java/org/xpfarm/pizza/consent/` — five files:
`ConsentService.java`, `PendingInvite.java`, `ConsentAction.java`, `ConsentedCommandRunner.java`,
`InviteOutcome.java`.

---

## 1. Consent package — invite lifecycle & data structures

**Storage: in-memory only, un-persisted.** `ConsentService` holds two `ConcurrentHashMap`s, both
keyed by the **invitee's UUID**:
- `pendingByInvitee : Map<UUID, PendingInvite>` — "at most one pending invite per invitee"
  (`ConsentService.java:63-64`).
- `timeoutTasks : Map<UUID, BukkitTask>` — the scheduled timeout for each pending invite
  (`ConsentService.java:66-67`).

There is **no disk/DB persistence** — the class javadoc calls these "in-memory, un-persisted travel
invites" (`ConsentService.java:26`). A server restart drops all pending invites.

**What a `PendingInvite` holds** (`PendingInvite.java:31-49`): `inviter` UUID, `invitee` UUID, a
`ConsentAction action`, an `AtomicBoolean resolved`, and a `volatile InviteOutcome outcome`. It is
deliberately Bukkit-free "pure state" so the race is unit-testable (`PendingInvite.java:28-30`).

**`ConsentAction`** (`ConsentAction.java:18-22`) is a sealed interface with two records:
- `Travel(String world)` — teleport the invitee to the inviter.
- `RunCommand(String command)` — dispatch an allowlisted command as console with `%target%` = the
  consenting invitee.

**Creation** — `ConsentService.invite(Player inviter, Player invitee, ConsentAction action,
String title, String content)` (`ConsentService.java:129-162`):
1. If the invitee already has a pending invite, that older one is settled as `SUPERSEDED` first
   (`:138-141`).
2. A new `PendingInvite` is created and put into `pendingByInvitee` **before** any prompt is shown
   (`:143-144`) — so both the Bedrock-form and Java-chat paths resolve the exact same object.
3. A timeout task is scheduled on the Bukkit scheduler at `max(1, timeout.toMillis()/50)` ticks and
   stored in `timeoutTasks` (`:146-149`).
4. The prompt is chosen (see §3).

**Resolution (single funnel)** — every outcome flows through `private settle(PendingInvite,
InviteOutcome)` (`ConsentService.java:230-239`): it calls `PendingInvite.resolve(outcome)`
(atomic `compareAndSet`, first caller wins, `PendingInvite.java:58-65`); if it won, it removes the
invite from the map **only if still current** (`pendingByInvitee.remove(invId, invite)` — a
superseded invite must not evict its replacement), cancels the timeout task, and runs `announce(...)`
on the main thread.

**Outcomes** (`InviteOutcome.java`): `ACCEPTED` (only outcome that can teleport), `DECLINED`,
`CLOSED` (dismissed / a party quit — "silence is not no"), `TIMED_OUT`, `SUPERSEDED`.

**TTL / cleanup / expiry:**
- TTL is `config.inviteTimeout()` (a `Duration`, default 60s per `ConfigParser.java:267`), passed
  into the `ConsentService` constructor (`PizzaPlugin.java:91`). Not per-invite configurable.
- Timeout fires `settle(created, TIMED_OUT)` (`ConsentService.java:147-148`).
- `forget(UUID)` (`ConsentService.java:206-219`) is the quit cleanup: called on
  `PlayerQuitEvent`, it settles the player's invite as `CLOSED` whether they hold it as invitee or
  sent it as inviter, so a late click on a stale message is a guaranteed no-op.

**Concurrency:** five racers can resolve one invite (accept, decline, supersede, timeout, form-close)
— guarded by the single `AtomicBoolean` CAS so exactly one wins from any thread
(`PendingInvite.java:19-26, 58-65`). Player-touching side effects are marshalled to the main thread
via `onMainThread(...)` (`ConsentService.java:248-254`).

---

## 2. The teleport-invite flow, end to end

The teleport case is `ConsentAction.Travel`. There is **no standalone invite command** — the flow is
driven entirely from the Pizza menu (see §4).

1. **Start.** Player opens `/pizza` → Travel menu → "Invite a friend" button (`invite: true`,
   `config.yml:127-130`). `MenuService.openInvitePicker` renders a picker of online players
   (`MenuService.java:350-366`). Selecting one fires `activateInvitePlayer`
   (`MenuService.java:374-384`), which null-checks the target is still online, builds a content
   string, and calls:
   `consent.invite(presser, target, new ConsentAction.Travel(invitePlayer.world()),
   "Travel Invite", content)` (`MenuService.java:382-383`).
2. **What the invitee sees.** See §3 — a Bedrock Cumulus modal (Accept/Decline), or a Java chat
   line naming `/pizza accept` and `/pizza decline`. The inviter gets "Request sent to <name>."
   (`ConsentService.java:160-161`).
3. **Accept/Decline mapping.** Java: `/pizza accept` → `ConsentService.accept(uuid)`,
   `/pizza decline` → `ConsentService.decline(uuid)` (`PizzaCommand.java:122-138`). Bedrock: the
   form's button1/button2 callbacks call the same `accept(invId)`/`decline(invId)`
   (`ConsentService.java:151-154`).
4. **On accept — the actual teleport.** `announce(...)` handles `ACCEPTED` → `ConsentAction.Travel`
   (`ConsentService.java:270-280`): if **both** inviter and invitee are still online,
   `invitee.teleport(inviter.getLocation())` plus a green message to each. The teleport is a direct
   in-process Bukkit `Player.teleport` to the **inviter's current location** — NOT a WorldCRUD
   dispatch.

**Relationship to WorldCRUD.** The consent/teleport-to-inviter path does **not** call WorldCRUD.
Pizza's WorldCRUD coupling is elsewhere and *ungated*: the plain "Go to %world%" travel button runs
`worldcrud teleport %world%` as `player-elevated` with a temporary `worldcrud.teleport` grant
(`config.yml:121-126`) — no consent involved. So in pizza today, "teleport to a world" =
`worldcrud teleport` (no consent), and "teleport to a person" = consent + native
`Player.teleport(inviter.getLocation())` (no worldcrud). The two never combine; there is no
consent-gated `worldcrud teleport` in pizza.

The `RunCommand` accept branch (`ConsentService.java:281-289`) *does* dispatch an allowlisted command
as console (via `ConsentedCommandRunner`, wired from `ActionDispatcher.dispatchConsoleCommand`,
`PizzaPlugin.java:88-90`) — this is how one could, in principle, run `worldcrud teleport` on accept,
but note it dispatches **as console** with only `%target%` substitution, not as the invitee with
their own location context.

---

## 3. Bedrock / Geyser vs. Java presentation

Presentation is chosen inside `ConsentService.invite` via `bridge.askConsent(...)`
(`ConsentService.java:151-159`), returning a boolean "was a form actually shown":

- **Bedrock (Floodgate present + player is Bedrock):** `FloodgateBridge.askConsent`
  (`FloodgateBridge.java:73-105`) builds a Cumulus `ModalForm` titled with `title`, body `content`,
  `button1("Accept")` / `button2("Decline")`. `validResultHandler` maps `clickedFirst()==true` →
  `onAccept`, else `onDecline`; `closedResultHandler` → `onClose` (fired on explicit dismissal **and**
  on quit-with-form-open). It re-checks `isFloodgatePlayer(uuid)` immediately before `sendForm`
  because `sendForm` silently returns `true` for a Java UUID (`FloodgateBridge.java:98-104`).
- **Java (or Floodgate absent):** `askConsent` returns `false`, and `invite` falls back to a chat
  message: `content + " Type /pizza accept or /pizza decline."` (`ConsentService.java:156-159`).
- **Isolation discipline.** `BedrockBridge` (`BedrockBridge.java`) names no Geyser/Cumulus type in
  any signature; only `FloodgateBridge` and `BedrockRenderer` import `org.geysermc.*`, constructed
  only after `BedrockBridge.create` confirms Floodgate is enabled (`BedrockBridge.java:67-72`).
  `floodgate` is `softdepend` (`plugin.yml:14`). Bedrock detection uses `isFloodgatePlayer(UUID)`,
  not the UUID-prefix trick (`FloodgateBridge.java:26-47`).

Both platforms resolve the *same* `PendingInvite` through the *same* `accept/decline/settle` seam,
so exactly one outcome wins regardless of platform (`ConsentService.java:48-53`).

---

## 4. Commands & permissions

`plugin.yml` declares exactly **one** command: `pizza` (aliases `menu`, `order`), usage
`/<command> [reload|accept|decline]` (`plugin.yml:18-22`). Subcommands are dispatched in
`PizzaCommand.onCommand` (`PizzaCommand.java:51-69`):

| Command | Effect | Permission guard |
|---|---|---|
| `/pizza` (bare) | opens `main` menu | `pizza.use` (default true) — `PizzaCommand.java:76` |
| `/pizza accept` | `consentService.accept(caller.uuid)` | `pizza.invite` (default true) — `PizzaCommand.java:127` |
| `/pizza decline` | `consentService.decline(caller.uuid)` | `pizza.invite` — `PizzaCommand.java:127` |
| `/pizza reload` | reparse config | `pizza.reload` (op) |
| `/pizza config refresh` | reset config to default | `pizza.reload` (op) |

Permissions (`plugin.yml:24-39`): `pizza.use`, `pizza.invite`, `pizza.curse`, `pizza.staff` (op),
`pizza.reload` (op).

**Critical shape for dispatch-reuse:** `accept`/`decline` take **no arguments** — they resolve
*the caller's own* single pending invite by the caller's UUID. **There is no command that
creates/sends an invite.** Invites are created only in-process by menu button handlers
(`MenuService.activateInvitePlayer` / `activatePickTarget`) calling `ConsentService.invite(...)`.
The inviter picks the target from a GUI player-picker menu, not by typing a name.

---

## 5. Reusability verdict (factual)

**Confirmed from map.md** (`.scratch/worldcrud-overhaul/map.md:63-65`): "`xpfarm-pizza` already
drives WorldCRUD via command dispatch (`worldcrud teleport %world%`, run-as player-elevated). Pizza
exposes **no API/ServicesManager** — integration is command dispatch + `config.yml` edits only."
Verified in source: no `ServicesManager` registration anywhere; the consent classes are
package-private-ish domain classes with no exported entry point. So any WorldCRUD→pizza reuse would
be **command dispatch only**.

**Verdict: the consent flow is NOT cleanly reusable by WorldCRUD via command dispatch.** Reasons:

1. **No invite-creation command exists.** The only consent-related commands are `/pizza accept` and
   `/pizza decline`, both zero-arg and both operating on the *caller's own* pending invite. To start
   an invite you must be inside pizza's menu code calling `ConsentService.invite(...)` in-process.
   WorldCRUD cannot dispatch a command to make pizza create "A invites B to island X" — no such
   command surface exists.
2. **`Travel` teleports to the inviter's live location, not to a WorldCRUD island/world.** The
   accept branch does `invitee.teleport(inviter.getLocation())` (`ConsentService.java:274`). There
   is no destination-by-world/coords consent action that lands someone on an island. `RunCommand`
   could run `worldcrud teleport ...` on accept, but only **as console** with `%target%` name
   substitution — no invitee-relative location, and still no command to *originate* that invite.
3. **In-memory, single-invite-per-invitee, non-persistent, non-configurable TTL.** Fine for pizza's
   ephemeral menu flow; skyblock "who may visit my island" semantics (per-island allowlists,
   persistence across restarts, possibly multiple standing invitations) are a different data model.
4. **The clean, reusable ideas are internal, not exposed.** The genuinely valuable parts —
   single-winner `AtomicBoolean` resolution, the platform-agnostic `BedrockBridge.askConsent`
   Accept/Decline seam, main-thread marshalling, quit cleanup — are *patterns to copy*, not APIs to
   call. They cannot be invoked across a plugin boundary; there is no API and no invite command.

**If dispatch-reuse were attempted, the only commands available are:**
- `/pizza accept` — zero args, resolves caller's own pending invite (needs `pizza.invite`).
- `/pizza decline` — zero args, same.
- (No invite/send command; no target argument on either.)

That is insufficient to build an invite-gated skyblock visit through pizza.

---

## Reuse vs. build-native decision inputs

**Reuse-by-dispatch (call pizza) — cost / limits:**
- Blocked at the start: no command creates an invite, so WorldCRUD literally cannot originate
  "A invites B." Would require *adding a new command + argument surface to pizza first* — i.e.
  changing pizza, not reusing it as-is.
- Even then, pizza's accept action teleports to the inviter's location or runs a console command —
  neither models "teleport B onto A's skyblock island." Would need a new `ConsentAction` in pizza.
- Zero-arg `accept`/`decline` keyed to a single pending invite can't express per-island visit
  invitations or multiple standing invites.
- No persistence: invites die on restart; a skyblock visit-permission model likely wants durability.
- Creates a hard runtime coupling to pizza being installed/enabled for a core WorldCRUD feature
  (today the coupling runs the other way — pizza depends on worldcrud).
- Upside if it worked: no new consent/race/Bedrock-form code in WorldCRUD; one shared UX; pizza
  already handles Geyser/Floodgate correctly.

**Build native in WorldCRUD — cost / gain:**
- Cost: reimplement the invite lifecycle — pending-invite store (keyed to fit skyblock semantics,
  likely persisted), single-winner resolution race (`AtomicBoolean` CAS pattern is small and
  copy-ready from `PendingInvite`), timeout scheduling + quit cleanup, and a `BedrockBridge`-style
  Accept/Decline seam (Cumulus modal + Java chat fallback) — plus WorldCRUD has **no GUI code today**
  (map.md:65), so the Bedrock-form path is net-new here.
- Cost: must re-solve the Geyser/Floodgate isolation discipline pizza already got right (soft-dep,
  no Cumulus type in shared signatures, `isFloodgatePlayer` detection, re-check before `sendForm`).
- Gain: destination = a WorldCRUD island/world directly (in-process teleport, no console-string
  round-trip); data model fits skyblock (per-island allowlists, persistence, multiple invites if
  wanted); no runtime dependency on pizza; full control over commands, args, and permissions.
- The pizza package is an excellent **reference implementation to copy patterns from** (the five
  files are small, well-documented, and unit-test-oriented), even though it is not an API to call.
