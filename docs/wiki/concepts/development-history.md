---
type: concept
summary: "v1.0 built in Phases 0–8 (Jun–Jul 2026); One UI redesign Phases 1–7, per-track artwork and custom tags (Oct–Nov 2026) on feat/oneui-redesign; tag sync with the PC, phases A–D (Nov 2026), on feat/tag-sync."
aliases: ["Timeline"]
tags: [history]
sources: ["[[sources/claude-md]]", "[[sources/custom-tags-roadmap]]", "[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-a-plan]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/tag-sync-phase-d-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/queue-restore-spec]]", "[[sources/per-track-artwork-spec]]", "[[sources/panel-resume-spec]]"]
updated: 2026-12-05
---
# Development history

v1.0 built in Phases 0–8 (Jun–Jul 2026); One UI redesign Phases 1–7, per-track artwork and custom tags (Oct–Nov 2026)
on feat/oneui-redesign; tag sync with the PC, phases A–D (Nov 2026), on feat/tag-sync.

- **v1.0.0** shipped on `main` 2026-07-23 (Phases 0–8, 2026-06-29 to 2026-07-23; prompt docs in
  `docs/08 Project/History/v1-phases/`).
- **One UI redesign** Phases 1–7, 2026-10-06 to 2026-11-04 ([[one-ui-design-system]], [[oneui-redesign-spec]]),
  with the **queue restore** side phase between 4b and 5 (designed 2026-10-12; [[playback-queue-restore]],
  [[queue-restore-spec]]), the Media3 1.11.1 upgrade (2026-10-14) and **panel resume** (2026-10-15: a
  `MediaLibraryService` for the System UI card, not delivered on One UI; [[panel-resume-spec]]).
- **Per-track artwork** committed `e129f3e` and pushed 2026-11-09, device-verified ([[per-track-artwork]],
  [[per-track-artwork-spec]]).
- **Custom tags** (cut from v1.0, asked for again 2026-11-09), built in four phases ([[custom-tags]],
  [[custom-tags-roadmap]]): foundation `dce76dd` (2026-11-10), assigning `eb9ebcb` (2026-11-11), managing `7f26949`
  and finding `1cb705b` (2026-11-12), each device-walked; all four pushed 2026-11-12.
- **Tag sync with the PC** (NTK roadmap step 3), phases A–D on `feat/tag-sync`, branched from `feat/oneui-redesign`:
  A, the network foundation `2eff352`; B, pair and sync by hand `5a99b72`; C (file updates) and D (automatic syncs on
  Wi-Fi only) together `68ce865`. B, C and D were walked with the real YouTubePlaylistService. Pushed, waiting for the
  user's merge ([[tag-sync]], [[tag-sync-roadmap]]; plans [[tag-sync-phase-a-plan]], [[tag-sync-phase-b-plan]],
  [[tag-sync-phase-c-plan]], [[tag-sync-phase-d-plan]]). Each later phase's plan was written from the landed code of the
  one before.
- Everything after v1.0 sits on `feat/oneui-redesign` (and tag sync on `feat/tag-sync` above it), waiting for the
  user's merge into `main`.
- Full dated history: `docs/08 Project/History/Timeline.md`; changes per version: `docs/08 Project/Changelog.md`
  (both in the authored [[knowledge-vault]]).

## Related
[[claude-md]], [[one-ui-design-system]], [[per-track-artwork]], [[custom-tags]], [[custom-tags-roadmap]],
[[knowledge-vault]], [[module-core-sync]], [[tag-sync]], [[tag-sync-roadmap]], [[oneui-redesign-spec]],
[[queue-restore-spec]], [[per-track-artwork-spec]], [[playback-queue-restore]], [[panel-resume-spec]]
Vault: [[Timeline]], [[Changelog]], [[v1.0 release]], [[One UI redesign]], [[Backlog]]

## Disagreements & open questions
- [[claude-md]]'s Current Status still calls `15821b4` the redesign's "last commit"; the branch has since moved on
  (`e129f3e` per-track artwork, then the custom-tags commits up to `1cb705b`). True for the redesign itself, but easy
  to misread. Still so on 2026-12-05.
