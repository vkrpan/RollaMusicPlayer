---
type: hub
status: active
date: 2026-11-13
tags: [project, roadmap]
related: ["[[00 Home]]", "[[Backlog]]", "[[Known Issues]]", "[[Changelog]]"]
---

# Roadmap

Planned work, in order. Each item's detail, sub-tasks and source live in [[Backlog]]; bugs and tech debt in
[[Known Issues]]. Everything here is the user's call to start.

## Next
1. **Merge `feat/oneui-redesign` into `main` and tag the release** (redesign, per-track artwork, custom tags):
   bump the version, regenerate the Baseline Profile, add the release to [[Changelog]] ([[Deployment]]).
2. **Verify the stock-Android resume card** on a stock device; it is designed but never seen
   ([[Panel resume targets stock Android]]).
3. **Investigate scroll performance** of the Tracks list against v1.0.0 (+35.9 % frame P90 on the emulator):
   benchmark `8f4ce3a` against HEAD and take a system trace ([[Known Issues]]).

4. **LAN tag sync with the PC** (NTK tag sync design, accepted 2026-11-15; hub
   `docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md`). This is rollout step 3, after YPS tagging and the YPS
   sync API:
   - pairing, "Sync with PC", automatic sync, and pending file updates;
   - replace `checkReleaseManifestNoInternet` (done in phase A, 2026-11-17: `checkReleaseManifestPermissions`);
   - update the `.claude/` agents, rules and skills that still forbid network code.

   See [[Network is allowed for LAN tag sync only]]. Roadmap [[2026-11-17-tag-sync-roadmap]]. Phase A (network
   foundation, [[core-sync]]) built 2026-11-17; the device probe passed on the Motorola. Next: phase B (pair and sync).

## Later
- **Custom tags follow-ups**: the phase 4 and phase 3 review minors, batched `FileTagPass` writes if the device shows a
  cost ([[Custom tags]]).
- **M4A writing** of `ROLLA_TAGS` and safe M4A tag saves (blocked by jaudiotagger; [[ROLLA_TAGS field]]).
- **Consolidations**: the shared per-file write loop, the picker pager sync in `:core:ui`, dispatcher qualifiers in
  `:core:common` ([[Known Issues]]).
- **Docs and tooling**: refresh `README.md` (still describes v1.0), the LLM wiki follow-ups, the compaction hooks in the
  committed settings, `Write` for the project agents ([[Backlog]]).

## Not planned
Network features beyond LAN tag sync: streaming, cloud, accounts, analytics, online lookups
([[Privacy first, LAN sync only]]); a live visualiser
([[Equaliser visualizer rejected]]).
