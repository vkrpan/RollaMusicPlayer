---
type: index
tags: [index, history]
related: ["[[00 Home]]", "[[v1.0 release]]", "[[One UI redesign]]", "[[Ledgers]]", "[[Backlog]]"]
---

# Timeline

Dates from `git log` and the specs. Newest first. Per version: [[Changelog]].

| Date | What | Notes |
|---|---|---|
| 2026-12-05 | Lifecycle agents beside the module owners (ADR-031, user's option 1): new [[kotlin-developer]], [[gradle-build-fixer]] and [[test-runner]]; [[code-reviewer]] rewritten for the LAN sync rule; [[test-writer]] writes new tests only; the 14 module agents gained "Use proactively" descriptions, the Write tool (all but the read-only auditor) and a precedence note; `CLAUDE.md` § Agents: who to dispatch when; first real [[vault-keeper]] run. Spec [[2026-12-05-lifecycle-agents-design]], plan [[2026-12-05-lifecycle-agents]]; uncommitted on `feat/tag-sync` | [[Lifecycle agents beside module owners]]; [[Agents]]; [[Backlog]] |
| 2026-12-02 | LLM wiki brought up to date with tag sync: vault-keeper ingested (`4f6393d`), then a full re-ingest of `CLAUDE.md` (`412e2b1`): new `module-core-sync`, the privacy page rewritten for "LAN sync only", Room v9 and the three network build checks; both pushed | [[LLM wiki beside the vault]]; [[Backlog]] (drift it found) |
| 2026-12-02 | Claude Code agents across NTK: Rolla gained [[vault-keeper]] (the controller may dispatch it to write the vault, user ruling); AFE and YPS each gained `csharp-developer`, `dotnet-build-fixer`, `test-runner`, `code-reviewer` and `vault-keeper` | [[Agents]]; [[Record knowledge in the vault]] |
| 2026-12-02 | NTK-KI-14 checked on `feat/tag-sync`: Manage tags strips a deleted tag from the phone's files at delete time, so YPS not echoing the phone's own delete loses nothing; the Y10/Y5.1 over-strip accepted (ADR-030); planner tests added, no code change; committed `21a0c6e`, pushed; the owner walk on the phone passed | [[A tag deleted on the phone is stripped from its files at once]]; [[Known Issues]] |
| 2026-11-17 → 11-27 | Tag sync with the PC on `feat/tag-sync`: phase A (network foundation, `2eff352`), phase B (pair and sync by hand, `5a99b72`), phase C (file updates: the banner, Apply with consent, the notification; device-tested and walked with a real strip from YPS), phase D (automatic syncs on Wi-Fi only: app start and resume, a list change, a 15-minute background check; Room v9; device-walked with the real PC). C and D committed together `68ce865` (2026-11-30) | [[Custom tags]]; [[core-sync]]; [[2026-11-19-tag-sync-phaseC-file-updates rulings]]; [[2026-11-26-tag-sync-phaseD-automatic-sync rulings]] |
| 2026-11-15 | The user replaced the offline rule with "privacy first, LAN sync only", so the custom tag lists can sync with YouTubePlaylistService on the PC (NTK tag sync design, accepted; Rolla is rollout step 3). Docs only, no code yet | [[Privacy first, LAN sync only]]; [[Network is allowed for LAN tag sync only]]; [[Custom tags]] |
| 2026-11-13 | Knowledge vault restructured into the numbered layout (00 Home … 99 Meta), `.obsidian/` moved to the repo root; new hub notes (overview, architecture, interfaces, data, operations, development, project); ADR numbers on decisions, `code:` on modules; `CLAUDE.md` re-ingested into the wiki; committed `e74f510` and pushed | [[Numbered vault structure]]; [[Document the project top-down]]; [[Vault conventions]] |
| 2026-11-12 | Custom tags phase 4 (finding and showing: chips in track lists and on Now Playing, Find tracks) built subagent-driven (Tasks 0–6 reviewed; final review Ready); JVM gate green; device Room 125/125; scroll A/B within 5 % of 7f26949; the user's walk passed — custom tags feature complete; committed `1cb705b`; the four custom-tags commits pushed to `origin/feat/oneui-redesign` | [[Custom tags]]; [[2026-11-12-custom-tags-phase4-finding]]; [[2026-11-12-custom-tags-phase4-finding rulings]] |
| 2026-11-11 → 11-12 | Custom tags phase 3 (managing: Manage tags screen, rename, delete with file clean-up, export/import) built subagent-driven (Tasks 1–5 reviewed; final review + fix wave); JVM gate green; device Room 124/124; the user's walk passed; committed `7f26949` | [[Custom tags]]; [[2026-11-11-custom-tags-phase3-managing]]; [[2026-11-11-custom-tags-phase3-managing rulings]] |
| 2026-11-10 → 11-11 | Custom tags phase 2 (assigning) built subagent-driven (Tasks 1–5 reviewed; final review + fix wave); JVM gate green; device Room 121/121; the user's walk passed; committed `eb9ebcb` (not pushed) | [[Custom tags]]; [[2026-11-10-custom-tags-phase2-assigning]]; [[2026-11-10-custom-tags-phase2-assigning rulings]] |
| 2026-11-09 → 11-10 | Custom tags phase 1 (foundation) built subagent-driven (Tasks 1–6, each reviewed; final review fixes); JVM gate green; device 117/117 and first scan of 91 files in 3 s on the Motorola; committed `dce76dd` (not pushed) | [[2026-11-09-custom-tags-phase1-foundation rulings]]; [[Custom tags]]; [[2026-11-09-custom-tags-phase1-foundation]]; [[core-tagio]] |
| 2026-11-09 | Custom tags: brainstormed, spec approved, roadmap and phase 1 plan written | [[Custom tags]]; [[2026-11-09-custom-tags-design]]; [[2026-11-09-custom-tags-roadmap]] |
| 2026-11-09 | Per-track artwork committed (`e129f3e`, with the knowledge vault; the compaction hook in `4dd862a`) and pushed to `origin/feat/oneui-redesign` | [[Per-track artwork]]; [[2026-11-08-per-track-artwork rulings]] |
| 2026-11-08 | Per-track artwork: bug found, spec approved, plan written | [[Per-track artwork]]; knowledge vault created ([[Record knowledge in the vault]]) |
| 2026-11-04 | One UI Phase 7 committed (`15821b4`) and pushed | calibration, kit polish, docs, release gate; [[2026-10-27-oneui-phase7-calibration-release rulings]] |
| 2026-10-22 → 10-27 | One UI Phase 6c: widget (`8f4ce3a`) | [[Widget design rules]]; [[2026-10-22-oneui-phase6c-widget rulings]] |
| 2026-10-21 | One UI Phase 6b: Search, tag editors, permission screen (`3e86d8b`) | device testing moves to the Motorola ([[Device tests run on the Motorola]]) |
| 2026-10-18 | One UI Phase 6a: details, sheets, dialogs, menus (`7edb0a7`) | [[2026-10-18-oneui-phase6a-details-sheets rulings]] |
| 2026-10-17 | One UI Phase 5: A–Z rail and library order (`99aa2ae`) | [[One library order]]; stock Android declared the target ([[Stock Android is the target platform]]) |
| 2026-10-15 | Panel resume (MediaLibraryService) | [[Panel resume targets stock Android]] |
| 2026-10-14 | Media3 1.11.1 upgrade | [[Media3 1.11 upgrade]] |
| 2026-10-12 | Queue restore; One UI Phase 4b Folders; Phase 4a library tabs | [[Playback queue restore]] |
| 2026-10-09 → 10-11 | One UI Phase 3: player, Equaliser, Settings | Phase 3 gate calls in [[One UI redesign decisions]] |
| 2026-10-07 → 10-08 | One UI Phase 2: Home shell | [[Home replaces the bottom navigation]] |
| 2026-10-06 | One UI redesign kickoff; Phase 1 tokens and kit | [[One UI redesign decisions]]; [[Subagents run on Opus]] |
| 2026-07-23 | **v1.0.0** released (merged, tagged, pushed) | [[v1.0 release]] |
| 2026-07-13 → 07-23 | v1 Phase 8: Album/Artist detail, artwork cache, audits, release build | `08 Project/History/v1-phases/PHASE8-POLISH-RELEASE.md` |
| 2026-07-10 → 07-12 | v1 Phase 7: home-screen widget | `08 Project/History/v1-phases/PHASE7-WIDGET.md` |
| 2026-07-09 → 07-10 | v1 Phase 6: Settings | [[Settings toggles rejected]] |
| 2026-07-08 | v1 Phase 5: Search | [[Search uses LIKE, not FTS4]] |
| 2026-07-05 → 07-07 | v1 Phase 4: tag editor | [[Tag writes go through a cache copy]]; [[Commits are user-triggered]] |
| 2026-07-04 → 07-05 | v1 Phase 3: equaliser | [[Equaliser visualizer rejected]] |
| 2026-07-01 → 07-04 | v1 Phase 2: playlists | — |
| 2026-07-01 | v1 Phase 1: player | — |
| 2026-06-29 → 06-30 | v1 Phase 0: bootstrap (scaffold, model, first vertical slice) | [[Multi-module architecture]] |

v1 phase prompt docs: [[v1 phase docs]]. Redesign summary: [[One UI redesign]].
