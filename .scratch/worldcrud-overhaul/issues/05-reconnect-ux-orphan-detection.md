# Reconnect UX & orphan-world detection design

Milestone: M2 — Reconnect feature
Type: grilling
Status: resolved
Blocked by: 01

## Question

"Reconnect" = easily re-attaching to worlds that exist on disk but aren't loaded/registered. With
the M1 registry (#01) in place, decide the reconnect model:

- **Auto vs. manual.** On startup, auto-load every registry world whose folder exists (this is
  largely what fixes bug #1 transparently) — plus an explicit `/worldcrud reconnect <name>` and a
  "reconnect all" for folders found on disk that aren't in the registry?
- **Orphan detection.** How to identify a "missing/orphaned" world: a world folder under the world
  container that (a) isn't loaded and (b) isn't in the registry. How to tell a Minecraft world
  folder apart from other directories (presence of `level.dat`?). Exclude the nether/end
  dimension subfolders.
- **Reconnect a world without its type/generator.** A skyblock world reconnected as plain NORMAL
  loads wrong (no custom generator). How does reconnect recover or ask for the type?
- **Feedback & safety.** What the admin sees (list of reconnectable worlds, dry-run?), and whether
  reconnect ever mutates disk or is purely load + register.
- **Command/permission surface.** New subcommand(s), permission node, tab-completion listing
  orphaned worlds.

This depends on #01 because the registry defines what "known" vs. "orphaned" means.

## Answer

Resolved via grilling. **M2 is a single-ticket milestone — this completes its spec.** Built on the
M1 registry (#01), which defines *managed* / *missing* / *orphaned* (see [CONTEXT.md](../../../CONTEXT.md)).

Reconnect is a **manual "reconcile registry ↔ disk"** operation:

- **Scope — full reconcile, three jobs:** (a) adopt **orphaned** folders (on disk, not in the
  registry), (b) **correct** an adopted world's type/generator (e.g. a skyblock world stuck as NORMAL
  so it loads without its generator), (c) **surface missing** registry worlds whose folder is gone.
- **Trigger — manual command only.** M1 already auto-loads known worlds at boot, so Reconnect is a
  deliberate admin action for the edge cases; no surprise auto-registration of stray folders.
- **Detection — `level.dat`, dimensions grouped, via M1's layout-aware resolver.** A directory is a
  world only if it contains `level.dat`, and `<name>_nether` / `<name>_the_end` are grouped with their
  base world (never separate managed worlds). **Correction from M1's build:** on Paper 26.1 worlds do
  **not** sit at `<container>/<name>` — they live under
  `<container>/<primary>/dimensions/minecraft/<name>`. M1 already built a **layout-aware resolver** for
  exactly this; M2's orphan scan must **reuse that resolver** rather than scanning the container's
  top level, or it will look in the wrong place and find nothing.
- **Type correction — admin arg + marker file.** `/worldcrud reconnect <name> [type]`: the admin can
  supply the correct type. Additionally, WorldCRUD writes a small **marker file** (world type +
  generator id) inside every world folder it *creates*, so Reconnect auto-detects and pre-fills the
  type for plugin-made worlds. Orphans without a marker fall back to the admin arg.
  - *Cross-milestone:* marker-writing is added to the **create** flow **in M2** (M1's create predates
    it). Worlds created by M1 before M2 ships simply have no marker and use the admin-arg fallback —
    the designed path, no rework needed.
- **Safety — non-destructive + report-first.** Reconnect only loads + registers; it **never deletes
  or moves** world files. `/worldcrud reconnect` first prints a report (orphaned / missing /
  type-mismatched), then applies. **Missing** entries are kept flagged and **never auto-purged** (the
  folder may return, e.g. remounted storage); a separate explicit **`/worldcrud forget <name>`**
  removes a missing entry from the registry.
- **Command / permission surface:** `/worldcrud reconnect` (report + apply all),
  `/worldcrud reconnect <name> [type]` (single), `/worldcrud forget <name>`; permission
  `worldcrud.admin`; tab-completion lists orphaned + missing world names.

**Sequencing:** M2 touches the create flow and registry that M1 also touches, so spin M2's `/sdd`
chip **after M1 lands** to avoid a merge conflict.
