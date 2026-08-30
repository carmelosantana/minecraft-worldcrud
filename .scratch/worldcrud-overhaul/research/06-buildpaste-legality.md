# BuildPaste legality & permitted-integration determination — findings

Milestone: M3 — Buildpaste support
Ticket: `.scratch/worldcrud-overhaul/issues/06-buildpaste-legality.md`
Type: research (read-only web research)
Date: 2026-08-29

> Facts only. The go/no-go + approach decision is a separate HITL ticket. Where something
> could NOT be found, it is marked **UNDETERMINED** — that absence is itself a finding.

---

## TL;DR

The earlier pass was wrong that no ToS/licensing exists. **BuildPaste has a full legal
suite** — Terms & Conditions, Acceptable Use Policy, Privacy Policy, Cookie/Refund policies,
and a German Impressum — hosted (rendered client-side) via WebsitePolicies.com and linked
from the site footer. The Terms contain a **directly relevant prohibited-use clause banning
"spider, crawl, or scrape,"** and reserve all IP to the operator. Governing law is **Germany**.

- The official plugin is **All Rights Reserved (closed source)** on every store (Modrinth,
  CurseForge, SpigotMC/Bukkit).
- There is **still no official/public API and no developer/programmatic-access documentation.**
  The intended integration path for server owners is: *install the official plugin.* Full stop.
- Directly calling the `cloudfunctions.net` endpoints (as the MIT CLI does) is **plausibly a
  Terms violation** (the spider/crawl/scrape prohibition + IP reservation + "circumvent
  security features"), and at minimum is **unauthorized** — there is no grant permitting it.
- The MIT license on `Dxrmy/buildpaste-cli` covers **that tool's own code only** — it confers
  **zero rights** over BuildPaste's service, endpoints, or build content.
- A sanctioned permission route **does exist**: email + Discord + a real German business entity.

**Bottom line: programmatic access is NOT permitted by anything we found, and is arguably
prohibited. This is a human risk call.**

---

## 1. Terms of Service / legal documents — FOUND (correcting the prior pass)

The footer of https://buildpaste.net/ links a complete legal suite. Each on-site page
(`/terms_and_conditions`, `/acceptable_use_policy`, `/privacy_policy`, etc.) is a thin shell
that renders the actual document client-side from **WebsitePolicies.com** — which is why the
first pass (and a plain fetch) saw only "Not an official Minecraft product…" boilerplate and
missed the substance. The real documents live at:

| Document | On-site URL | Actual content URL |
|---|---|---|
| Terms & Conditions | https://buildpaste.net/terms_and_conditions | https://app.websitepolicies.com/policies/view/ki079xmk |
| Acceptable Use Policy | https://buildpaste.net/acceptable_use_policy | https://app.websitepolicies.com/policies/view/h5ypvpt7 |
| Privacy Policy | https://buildpaste.net/privacy_policy | https://app.websitepolicies.com/policies/view/8fn31qqk |
| Cookie Policy | https://buildpaste.net/cookie_policy | (not retrieved; not relevant) |
| Refund Policy | https://buildpaste.net/refund_policy | (not retrieved; premium-purchase only) |
| Imprint / Impressum | https://buildpaste.net/impressum | (German business identity — see §4) |

### 1a. Terms & Conditions — the load-bearing clause

The **Prohibited Uses** section enumerates, verbatim, that you may not use the service:

> "(h) to spam, phish, pharm, pretext, **spider, crawl, or scrape**; … or (j) to interfere
> with or **circumvent the security features** of the Website and Services, third party
> products and services, or the Internet."

(Full list, verbatim: (a) unlawful purpose; (b) solicit unlawful acts; (c) violate laws;
(d) infringe IP of us or others; (e) harass/abuse/discriminate; (f) false/misleading info;
(g) upload viruses/malicious code; (h) spam/phish/pharm/pretext/**spider/crawl/scrape**;
(i) obscene/immoral; (j) interfere with or circumvent security features.)

This is the standard WebsitePolicies boilerplate list — but it is **in force**, it is the
governing contract for using the Website and Services, and clause (h) is squarely on point for
an automated client that pulls build data out of the backend. Clause (j) plausibly reaches
calling undocumented endpoints that bypass the intended plugin/browser interface.

**Intellectual Property** section (verbatim gist):

> "This Agreement does not transfer to you any intellectual property owned by **Leander
> Kormann Webservices** or third parties, and all rights, titles, and interests in and to such
> property will remain … solely with Leander Kormann Webservices."

**User Content license** (what uploaders grant BuildPaste):

> "You grant us the license to use, reproduce, adapt, modify, publish or distribute the
> Content created by you … for commercial, marketing or any similar purpose."

Note the **asymmetry**: uploaders grant BuildPaste a broad commercial license to *their*
builds; nothing in the Terms grants *users* (or third-party developers) any reciprocal right
to extract, redistribute, or programmatically consume builds. The paywalled "premium" builds
sit under this same all-rights-reserved IP umbrella.

**Governing law / jurisdiction:** "governed by the laws of **Germany** … exclusive
jurisdiction and venue … the courts located in Germany."

**Words that are ABSENT from the Terms** (checked explicitly): "API", "programmatic",
"automated", "robot", "software", "reverse", "decompile", "interface". So there is **no clause
that explicitly names API access one way or the other** — the only hooks are the general
spider/crawl/scrape and circumvent-security prohibitions. This makes the API question
**contractually ambiguous in wording but not permissive**: nothing authorizes it, and the
closest-matching clause forbids the scraping-shaped behavior.

### 1b. Acceptable Use Policy

Standard WebsitePolicies AUP. Prohibits malware distribution, IP infringement, "Use or
distribution of tools designed for compromising security," "Accessing another network without
permission, including to probe or scan for vulnerabilities or breach security or
authentication measures," DoS/overload, and "any other activities that degrade the usability
and performance of the Website and Services."

The AUP does **not** independently name bots/scraping/crawling/API/reverse-engineering — that
prohibition lives in the Terms (§1a clause h). The AUP's operative additions for us are the
**overload/degradation** clauses: a third-party plugin hammering the unauthenticated
cloudfunctions endpoints at scale could be argued to "degrade usability and performance."

---

## 2. Official plugin license & the "coexist / defer" path

**License: All Rights Reserved (closed source) on every distribution channel.**

- Modrinth (https://modrinth.com/plugin/buildpaste): listed **"Licensed ARR"**, no source
  link, no redistribution grant. Description confirms builds are "stored in a database and
  load instantly" — i.e. the plugin is a thin client to the remote backend.
- CurseForge (https://www.curseforge.com/minecraft/bukkit-plugins/buildpaste): **"All Rights
  Reserved."**
- SpigotMC / dev.bukkit.org listings exist; nothing there grants source or redistribution.
- Author is credited as `mistrx_`; the legal operator is **Leander Kormann Webservices** (§4).

**Assessment of "coexist with / defer to the official plugin":** This is the **lowest-legal-risk
path by a wide margin**, because it involves **no** access to BuildPaste's service, endpoints,
or content by worldcrud at all:

- worldcrud would **not** call any BuildPaste endpoint, **not** ship or bundle any BuildPaste
  code, and **not** redistribute any build content — so the Terms' prohibited-uses and IP
  clauses are not triggered, and the ARR plugin license is not implicated (we neither copy nor
  redistribute it).
- The interaction would be limited to detecting the official plugin at runtime and delegating
  paste/undo to it via Bukkit's public plugin/command API (soft-depend, dispatch commands, or
  hook the services manager). That is ordinary server-plugin interop, not reuse of their IP.
- Residual caveat: this creates a **hard runtime dependency on a closed-source plugin we don't
  control** (it can change command names, break, or be pulled), and we must be careful **not**
  to cache, re-expose, or re-serve build data we obtain through it in a way that redistributes
  BuildPaste content. But contractually it is far cleaner than touching the backend directly.

---

## 3. Directly calling the cloudfunctions endpoints (as the CLI does)

Endpoints in question (from the established facts): `us-central1-buildpastemod.cloudfunctions.net/v1/*`,
unauthenticated, reverse-engineered by the third-party CLI.

**Does it plausibly violate located terms?** Yes, plausibly:

1. **Terms §1a(h)** — "spider, crawl, or scrape." An automated client that enumerates/pulls
   build data from the backend is scraping-shaped behavior the Terms prohibit.
2. **Terms §1a(j)** — "circumvent the security features … of the Website and Services." Calling
   undocumented backend endpoints outside the sanctioned plugin/browser path is arguably
   circumventing the intended access controls (even if those controls are weak/absent).
3. **AUP overload/degradation** — at scale, could degrade service.
4. **IP reservation** — pulling and using premium/user builds programmatically uses content
   whose rights are reserved entirely to Leander Kormann Webservices, with no user-side grant.

**Is it merely ambiguous?** Partly. Because the Terms never say the word "API" and there is no
published API policy, one could argue the specific act isn't named. But **"absence of an
explicit ban" is not permission** — there is affirmatively **no grant** of programmatic access
anywhere, the closest-matching clauses lean *against* it, and IP is fully reserved. Under
German contract law (the governing law), and given the site's ToS acceptance model, the safe
reading is **unauthorized and probably prohibited**, not "permitted because unmentioned."

The endpoints are also unauthenticated and explicitly liable to break — so even setting law
aside, they are an unsanctioned surface with no stability or permission guarantee.

---

## 4. Sanctioned contact / permission route — FOUND

There is a real, reachable operator, so requesting explicit sign-off is a viable option:

- **Support email:** support@buildpaste.net (footer + Impressum)
- **Terms/legal contact email:** buildpaste@gmail.com (listed inside the Terms document)
- **Discord:** https://discord.gg/jf7TUVybrm
- **Legal entity (Impressum):** "Leander Kormann c/o Block Services", Stuttgarter Str. 106,
  70736 Fellbach, Germany · phone +49 1522 4609541 · VAT DE353318556
- **Operator of record in Terms:** "Leander Kormann Webservices" (Marburg/Fellbach, Germany)
- Related sister site under the same operator: https://buildguides.net (has its own
  Terms/AUP/**DMCA policy** — relevant if content reuse ever comes up).

A written request to support@buildpaste.net (cc the Discord) asking for permission to
integrate — or, better, asking whether they'll expose/bless an official API or endorse the
coexist path — would convert today's ambiguity into a documented yes/no.

---

## 5. MIT license of `Dxrmy/buildpaste-cli` — scope

- The repo is **MIT-licensed**. The README presents it plainly as a CLI to download builds; it
  contains **no disclaimer** about being unofficial/unauthorized and **no reference to
  BuildPaste's terms**.
- **What MIT covers:** only the CLI's **own source code**. We may freely read, reuse, and adapt
  *its code* (including its knowledge of the endpoint URLs and request shapes) under MIT.
- **What MIT does NOT cover:** it grants **no rights** over BuildPaste's **service, endpoints,
  or build content**. Dxrmy cannot license what Dxrmy doesn't own. The fact that the CLI hits
  those endpoints — and that its author asserts no authorization — is **not evidence that doing
  so is permitted.** BuildPaste's Terms (§1–3) still govern any actual calls we'd make,
  regardless of where we learned the endpoints.
- Net: MIT is a green light to *reference the technique*, and an orange/red light on *using the
  service that way*, which is governed by BuildPaste's Terms, not by MIT.

---

## What is FOUND vs. UNDETERMINED

**FOUND**
- BuildPaste **does** have Terms, AUP, Privacy, Refund, Cookie policies + a German Impressum
  (prior "no ToS" conclusion corrected). Real URLs captured above.
- Terms **prohibit** spider/crawl/scrape and circumventing security; **reserve all IP**; grant
  BuildPaste (not users) a broad license over uploaded builds; **governed by German law**.
- Official plugin is **All Rights Reserved / closed source** on Modrinth, CurseForge, Bukkit.
- **No** official/public API and **no** developer/programmatic-access docs anywhere; sanctioned
  path for server owners is "install the plugin."
- A concrete **permission/contact route** exists (email, second legal email, Discord, entity).
- `buildpaste-cli` is **MIT** (code only); no authorization disclaimer either way.

**UNDETERMINED**
- No clause **explicitly** names "API"/"automated access" — so direct-endpoint use is
  **contractually unaddressed by name**, though the scraping/security clauses lean against it.
  (Absence of an explicit ban ≠ permission.)
- Whether the operator would **grant** permission or bless a coexist/API path — unknown until
  asked (see §4).
- Exact rate limits / enforcement posture on the cloudfunctions endpoints — not published.

---

## Residual risk & the human decision (go/no-go inputs)

**Residual risk profile of each approach:**

| Approach | Legal/contractual risk | Notes |
|---|---|---|
| **Coexist / defer to official plugin** | **Low** | No endpoint calls, no code reuse, no content redistribution. Ordinary Bukkit interop. Main risk is technical (dependency on a closed plugin) + not re-serving its content. |
| **Direct cloudfunctions calls (CLI-style)** | **Medium–High** | No authorization exists; Terms §(h)/(j) + IP reservation lean against it; unauthenticated + unstable; German-law ToS. "Unmentioned API" is not consent. |
| **Direct calls after written permission** | **Low–Medium** | Converts ambiguity to a documented yes; still on undocumented endpoints unless they publish an official API. |

**What a human must decide (this is explicitly a HITL call):**
1. Risk appetite: is "not explicitly banned but plausibly prohibited + fully IP-reserved,
   under German jurisdiction" acceptable for shipping direct-endpoint integration? (Recommend: no,
   not without contact.)
2. Preferred path: **(a)** coexist/defer to the official plugin (lowest risk, real dependency
   cost), **(b)** email support@buildpaste.net / buildpaste@gmail.com + Discord for explicit
   permission or an official API before building anything, or **(c)** proceed on direct
   endpoints accepting the risk (not recommended).
3. If any build content is ever cached or surfaced by worldcrud, a separate content-reuse/IP
   decision is required (builds are all-rights-reserved; premium is paywalled).

This ticket resolves on facts gathered. The go/no-go + approach selection is the follow-up HITL
ticket.
