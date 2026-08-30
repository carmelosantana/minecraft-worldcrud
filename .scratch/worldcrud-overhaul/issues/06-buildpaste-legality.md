# Buildpaste legality & permitted-integration determination

Milestone: M3 — Buildpaste support
Type: research
Status: resolved
Blocked by: —

## Question

This is the **gate** for the entire buildpaste milestone. Research established that buildpaste.net
is a commercial, closed-source service with (a) **no official public API** — the only known
endpoints are reverse-engineered from a third-party MIT CLI and are unauthenticated + liable to
break; (b) **no discoverable ToS/licensing** governing programmatic access or reuse of
user-uploaded/premium builds; (c) an **existing official Paper/Spigot plugin** that already does
`/paste`, `/undopaste`, `/buildhistory`, and permissions; and (d) premium builds behind a paywall.

Before choosing any technical approach (the approach fork is fog blocked on this), determine what is
actually *permitted*:

- Find and read any actual buildpaste.net Terms of Service / API terms / acceptable-use / licensing
  (the first research pass could not locate them — dig harder: footer links, wiki, store listings,
  Discord, contact page).
- Determine the licensing of the **official plugin** and whether "coexist with the official plugin"
  (defer paste/undo to it) is the low-risk path.
- Identify the intended/sanctioned integration path for server owners and whether calling the
  cloudfunctions endpoints directly would violate anything.
- Surface the contact/permission route if we'd want explicit sign-off.

Deliverable: findings to `.scratch/worldcrud-overhaul/research/06-buildpaste-legality.md`. This
ticket **resolves** once the facts are gathered; the **go/no-go + approach decision** is a HITL
follow-up ticket that graduates from the fog once this lands (the user must make the risk call).

## Answer

Full findings: [research/06-buildpaste-legality.md](../research/06-buildpaste-legality.md). The earlier
"no ToS found" conclusion was **wrong** — the legal docs render client-side from WebsitePolicies.com,
so plain fetches missed them. Facts:

- **BuildPaste has full Terms** (governing law: **Germany**; entity: Leander Kormann Webservices).
  They **prohibit** scraping/crawling/spidering (clause h) and circumventing security features
  (clause j). All IP reserved; uploaders grant BuildPaste a commercial license but users get **no
  reciprocal extraction/redistribution right**.
- Terms never name "API"/"automated"/"reverse" — direct-endpoint use is **unaddressed by name**, but
  the closest clauses lean against it. Absence of an explicit ban ≠ permission.
- **Official plugin = All Rights Reserved / closed source** (Modrinth, CurseForge, Spigot). No source,
  no redistribution grant. Still **no public API / dev docs**; sanctioned server path = install it.
- `Dxrmy/buildpaste-cli` MIT covers only the tool's code (endpoint *technique* is free to reference);
  confers zero rights over BuildPaste's service/content.
- Permission route exists: support@buildpaste.net, Discord, German entity contact.

**Risk ranking:** coexist/defer to official plugin = **LOW**; direct cloudfunctions calls =
**MED–HIGH** (no authorization, clauses lean against, unstable endpoints, German jurisdiction);
direct calls after written permission = LOW–MED.

Facts gathered → this ticket is resolved. The **go/no-go + approach decision** graduated to the HITL
ticket [#09](09-buildpaste-go-no-go.md).
