# Research — xpfarm-pizza consent / invite pattern

Type: research
Status: resolved
Blocked by: —

## Question

Document xpfarm-pizza's consent / pending-invite / Accept-Decline flow (the `consent/` package) as a
reference for an invite-gated skyblock visit: lifecycle & storage, the teleport-invite path, Bedrock
vs Java presentation, the command/permission surface, and a factual reuse-by-dispatch vs. build-native
verdict.

## Answer

Resolved by read-only research subagent. Full findings:
[research/pizza-consent-pattern.md](../research/pizza-consent-pattern.md). Key facts:

- **Storage:** purely in-memory, un-persisted. `pendingByInvitee: Map<UUID,PendingInvite>` keyed by
  the *invitee*; ≤1 pending invite per invitee; drops on restart.
- **Lifecycle:** `invite(...)` supersedes prior, registers before prompting, schedules a **60s**
  timeout; every outcome (ACCEPTED/DECLINED/CLOSED/TIMED_OUT/SUPERSEDED) funnels through one
  `settle()` guarded by a **single-winner `AtomicBoolean` CAS**; `forget(uuid)` cleans up on quit.
- **Accept teleports** directly to the **inviter's live location** (`invitee.teleport(
  inviter.getLocation())`) — **not** via WorldCRUD. Pizza's `worldcrud teleport %world%` is a
  separate, *ungated* travel button; no consent-gated worldcrud path exists.
- **Bedrock vs Java:** Cumulus ModalForm (Accept/Decline) for Floodgate players; chat +
  `/pizza accept|decline` fallback for Java. Clean Geyser softdep isolation.
- **Commands:** only `/pizza accept` / `/pizza decline` (zero-arg, resolve the caller's own pending
  invite). **No command originates an invite** — invites are created in-process from menu handlers.
- **Verdict: NOT reusable by dispatch.** Pizza exposes no API; no command can express "A invites B,"
  and accept can't land on a WC island. **Build native, copy the pattern** (single-winner race,
  platform-agnostic Accept/Decline seam, quit cleanup). Native gains: direct in-process teleport to an
  island, a fitting persistent data model, no pizza dependency. → informs Chip B.
