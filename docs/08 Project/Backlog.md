---
type: index
status: open
date: 2026-11-08
tags: [backlog, index]
related: ["[[Timeline]]", "[[Roadmap]]", "[[Known Issues]]", "[[Custom tag system is cut]]", "[[Per-track artwork]]"]
source: "CLAUDE.md (moved into the vault 2026-11-08)"
---

# Backlog

Open work, newest first. Each item links to its source. This is the working list; [[Roadmap]] orders the planned
work and [[Known Issues]] indexes the bugs and tech debt by module: keep the three in step.

## In flight (2026-11-08)

- [ ] **Tag sync with the PC** (NTK rollout step 3; [[2026-11-17-tag-sync-roadmap]]), branch `feat/tag-sync` from
  `feat/oneui-redesign`. Phase A (network foundation, [[core-sync]]) committed `2eff352` (2026-11-18). Phase B (pair and
  sync by hand: Room v8 queue, `TagSyncRepository`, `TagSyncEngine`, pairing screen, Manage tags menu and status line)
  built, reviewed and walked by the user with the real PC on the Motorola (2026-11-18), committed `5a99b72`. Phase C
  (file updates: the banner, Apply with consent, the notification; [[2026-11-19-tag-sync-phaseC-file-updates]]) built,
  reviewed, device-tested (Room 153/153) and walked by the user with a real strip from YPS (2026-11-26). Phase C
  closed: Apply reads each file fresh and writes `(inFile − removed) ∪ (added ∩ known)`; a damaged pending row is
  dropped with a warning; an import while paired runs under the engine's lock. Phase D (automatic syncs on Wi-Fi only,
  the user's ruling 2026-11-26; [[2026-11-26-tag-sync-phaseD-automatic-sync]]; Room v9, `ACCESS_NETWORK_STATE`): Tasks
  1–4 built and reviewed, final review and fix wave done (2026-11-26); device gate passed (Room 154/154, widget on
  WorkManager 2.10.1, `tag-sync-check` in jobscheduler) and the owner's walk with the real PC passed (2026-11-27), after
  walk fix W1 ([[2026-11-26-tag-sync-phaseD-automatic-sync rulings]]). **Phases C and D committed together
  `68ce865` and pushed (2026-11-30).** Follow-ups: the 20 deferred minors in that rulings note (none user-visible);
  optional device check of the notification ask at the next pairing.
  NTK-KI-14 checked 2026-12-02 (YPS never echoes a client's own delete strip): Rolla strips its files at delete time,
  so it follows the remaps in effect and a lost answer takes nothing; the Y10/Y5.1 over-strip is accepted, no code
  change, three planner tests pin it ([[A tag deleted on the phone is stripped from its files at once]]); committed
  `21a0c6e` and pushed. The owner walk on the phone passed (2026-12-02).
  Carried into phase D:
  - Phase D's triggers must share `TagSyncEngine.runExclusive` (not reentrant) and keep the paired import's lock.
  - ~~Notification on Android 13+ needs `POST_NOTIFICATIONS`~~ done 2026-11-26: declared and asked after a pairing
    ([[The app asks for notification permission after pairing]]); the ask is device-verified at the next pairing.
  - Pairing's first sync may post the notification while Pair with PC covers Manage tags (API ≤ 32 only; product call).
  - The paired import waits for a running sync with no progress line (phase C Task 5 Minor 2).
  - A cancelled HTTPS exchange is not interrupted (no overall deadline).
  - Cross-system (hub): the sync request carries no client counters. ~~YPS `--pairing-code` prints the fingerprint
    ungrouped while the phone shows groups of 4~~ resolved by YPS KI-29 (YPS `6f37136`, committed, deployed and pushed
    2026-11-24: 16 groups of 4, as the pairing screen shows it).
  - Host names go to the system resolver before the private-address check; with Android Private DNS (strict) a typed
    name like `pc.lan` reaches a public resolver. Store the discovered literal at pairing; resolve a name only when the
    owner typed one (final review m4).
  - `checkNoNetwork` scans import lines only (fully-qualified `java.net` use, `java.nio.channels`, `android.net`,
    WebView are not caught).
  - LLM wiki: `docs/wiki/concepts/offline-privacy-architecture.md` is stale; run `/wiki-ingest` for the phase A plan,
    roadmap and [[core-sync]] (wiki pages are never hand-edited).
  - Flaky outside this work (seen under a `--rerun` of every module, green in the gate): `:feature:widget`
    `MusicWidgetContentTest > pausedStateShowsPlay`, `:core:media` `PlaybackSessionArtworkTest >
    playbackSession_noPicture_loadsThePlaceholderThroughTheSongArtworkLoader`.

- [ ] **Vault restructure (2026-11-13)**: `docs/` moved to the numbered layout and `.obsidian/` to the repo root
  ([[Numbered vault structure]]); committed `e74f510` and pushed 2026-11-13. Follow-ups: the wiki re-ingest (done 2026-11-13), the
  `README.md` refresh ([[Known Issues]] "Docs drift"), open the repo root in Obsidian once to check the excluded
  folders and the Templates/Daily notes paths.
- [x] **Per-track artwork**: committed `e129f3e` and pushed 2026-11-09 (hook script `4dd862a`). See [[Per-track artwork]].
- [ ] **Merge `feat/oneui-redesign` into `main`** (the One UI redesign and per-track artwork): the user's call.
  - Done 2026-11-09: `:core:database:connectedDebugAndroidTest` on the Motorola, 104 tests, 0 failures (Task 5's
    reshaped Artist, Folder and artist-search SQL).
  - Outside changes (final review M3/M4, ruling P28): after another app edits a track's tags, or a startup sync finds
    a newer file, the current track's Now Playing, mini-player, notification and widget keep the old artwork value until
    the track changes (lists update). Fix: after `LibraryIndexer.sync`, call `updateSongMetadata` for changed rows in the
    queue (crosses `:core:data` → `:core:media`).
  - Performance minors from the final review (M1 no-picture binds take the IO hop, M2 uncapped decodes, M5 one extra
    decode per save, M6 undecodable pictures re-read per bind): left by ruling P28; see the run's final review.
- [ ] **Merge `feat/oneui-redesign` into `main`** and tag the release (the user's call). See [[One UI redesign]].
- [ ] **Install the staged superpowers-extras update** (`~/.claude/task-observer-workspace/skill-updates/2026-11-08/`).
- [x] **Custom tags and subtags** (asked 2026-11-09; all four phases built and device-walked by 2026-11-12; the follow-ups below stay open): replaces [[Custom tag system is cut]]. Spec approved
  ([[2026-11-09-custom-tags-design]]); four phases ([[2026-11-09-custom-tags-roadmap]]). Phase 1
  ([[2026-11-09-custom-tags-phase1-foundation]]) complete, device-verified, committed `dce76dd`. Phase 2
  ([[2026-11-10-custom-tags-phase2-assigning]]) complete, device-walked, committed `eb9ebcb`. Phase 3
  ([[2026-11-11-custom-tags-phase3-managing]], Manage tags) committed `7f26949`; phase 4
  ([[2026-11-12-custom-tags-phase4-finding]], Find tracks, chips) complete, device-walked and committed `1cb705b` and pushed (2026-11-12). Progress and notes in [[Custom tags]].
  - Phase 4 minors (final review): a tag chip's fill matches the selected-row highlight (pill edge vanishes);
    `FindTracksRoute` parameter order; Find tracks' cached results can play an old list in a short window after > 5 s
    away; a `ContrastTest` comment (strip sits on the panel); an opt-in warning in `SongCustomTagsViewModelTest`.
  - Phase 4 task minors: the links→`CustomTagIds` mapping and the tie-break comparator duplicated in `SongFinder`;
    no test for a song added/removed re-emit, `TagChipLine` re-show after a width change, the `RemovableChip` footprint,
    Outline pixels and RTL, the merged row "Tags: …" description or the Home → Tracks Find-tracks wiring; a stale
    Now Playing test comment; Find tracks' two chained `WhileSubscribed` (~10 s linger), no retry after a lists failure,
    `@VisibleForTesting` keys, Year chip shows the typed text, a focused lower field can slip under the keyboard when
    the first chip appears (walk check).
  - Batch the `FileTagPass` writes (one transaction per 50 files instead of per file) if the device probe shows the
    first pass costs CPU or scroll smoothness (final review I3, Ruling 11).
  - M4A writes: decided 2026-11-10, MP3 and FLAC only (M4A writing is a possible later item). The apply-after-reset
    race is fixed (phase 2 Task 1, Room v7).
  - Create's non-duplicate database errors are uncaught in both editors (needs an error copy).
  - Single editor: a tick pruned by an import and made known again by a later import is not re-ticked (shows unticked;
    Save keeps it). Re-tick `prunedIds ∩ known` on each non-fallback emission (phase 3 final fix re-review N1).
  - Single editor: the save-time fresh copy can stay in the cache after a cancellation right as
    `createEditableCopy` returns, or as a partial copy after an IO failure; nothing sweeps that folder and no test pins
    the deletion (phase 3 final fix re-review N2). Each MP3/FLAC save also costs one extra full copy (consider reading
    only the field).
  - Manage tags delete asks write consent for, and copies, M4A/WAV/OGG files it can never write; filter them out
    before consent (phase 3 final review M1).
  - Manage tags delete re-encodes `ROLLA_TAGS` canonically in every file it touches, dropping junk entries,
    out-of-range IDs and extra keys (phase 3 final review M2).
  - After a lists failure the editors still offer the picker (empty, ticks invisible) and Create; disable the rows
    instead (phase 3 Task 5 fix re-review).
  - Create in the picker ticks its new ID before the lists contain it; tick only once the lists emit it, to close the
    (unreachable today) stale-emission prune race for good (phase 3 Task 5 review).
  - FLAC artwork kept on a `ROLLA_TAGS` write: still untested.
  - Extract the per-file write loop (consent, editable copy, API 29 recovery, finalizer) shared by
    `SelectionArtworkViewModel`, `BatchTagEditorViewModel` and the Manage tags delete; `retryPersist` exists three times
    (custom tags phase 3 review).
  - Extract the picker's pager sync and empty state into `:core:ui` (`CustomTagPagerSync`), shared by
    `CustomTagPickerSheet` and the Manage tags screen (~40 duplicated lines, phase 3 Task 3 review).
  - R8 keep rule for `RollaTagsFileIo`'s static jaudiotagger logger field (`:core:tagio` consumer rules), so release
    keeps jaudiotagger at WARNING (final fix re-review).
  - Distinguish an absent `ROLLA_TAGS` from an undecodable one in `RollaTagsFileIo.read`; then both editors fail that
    song instead of replacing the unreadable value when tags change (phase 2 Ruling 10).
  - An MP3/FLAC whose `ROLLA_TAGS` can't be read shows "Tags can be saved to MP3 and FLAC files only." — the wrong
    reason; needs its own copy.
- [ ] **Bug (existing, found 2026-11-09): saving tags on an M4A erases other apps' custom fields.** jaudiotagger's
  commit drops every freeform atom its `Mp4FieldKey` enum does not list
  ([[jaudiotagger cannot write unknown M4A freeform atoms]]). Affects the [[Tag editor]] now and blocks writing
  `ROLLA_TAGS` to M4A ([[Custom tags]]). Decide with the M4A question before custom tags phase 2.
- [ ] **LLM wiki follow-ups** (first ingest 2026-11-09, [[LLM wiki beside the vault]]), all the user's call:
  - [x] `docs/log.md` (a stray log scaffold) is gone (checked 2026-11-13).
  - [x] The wiki is the vault's entry point (2026-12-05): `CLAUDE.md` "Vault first, entered through the wiki", the
    agent preambles and [[Record knowledge in the vault]] route questions through `docs/wiki/index.md`; 44 wiki pages
    end `## Related` with a `Vault:` line ([[LLM wiki beside the vault]]). Uncommitted.
  - Next, the user's call: file `/wiki-query` answers in `docs/wiki/answers/` for the recurring cross-module
    questions; commit the scratchpad lint script as a repo script that `/wiki-lint` runs; ingest the six
    `.claude/rules` files, the Media3 upgrade spec and the panel-resume plan.
  - Commit or git-ignore the plugin code (`.obsidian/plugins/karpathywiki`, 4.8 MB, and `claude-code-ide`; untracked
    since the move to the repo root on 2026-11-13). `community-plugins.json` is tracked; plugin `data.json` stays
    git-ignored.
  - [x] Re-ingested `CLAUDE.md` on 2026-11-13 after [[Numbered vault structure]]: the wiki's pages no longer cite
    the old vault paths (older `wiki/log.md` entries keep them as history). New minor drift it found: the schema
    scopes page-name uniqueness to "the `docs/` vault" while the vault is now the repo root.
  - The plugin's extraction granularity is `standard`; the user's notes suggest Coarse or Minimal to save API cost.
  - Uncommitted: the wiki scaffold, the CLAUDE.md schema section, the `/wiki-*` commands, the `.gitignore` lines.
- [ ] **Drift the first wiki ingest found** (fix in the raw sources, not the wiki):
  - [[Ownership map]] lists `:app/.../di/**` modules; `:app` has no `di/`. `DatabaseModule` is in
    `:core:database/di`, `PreferencesModule` in `:core:datastore/di`; `MediaModule` and `ImageModule` do not exist.
  - `CLAUDE.md` Notes say "Use Material Design 3 components throughout"; [[Build UI from tokens and the kit]] wins.
  - `CLAUDE.md` Current Status still calls `15821b4` the redesign's last commit; the branch is at `e129f3e`.
  - Found by the full re-ingest of 2026-12-02 (recorded in the wiki's open questions):
    - `CLAUDE.md` says "No Retrofit/OkHttp", but `checkReleaseNetworkLibraries` allows Coil's OkHttp.
    - [x] [[core-sync]] has no owner agent in `CLAUDE.md` or the [[Ownership map]]. Closed 2026-12-05: owner
      [[kotlin-developer]] in both ([[Lifecycle agents beside module owners]]).
    - [x] The [[Ownership map]] has no `docs/` → [[vault-keeper]] row (`CLAUDE.md` has one). Closed 2026-12-05: the
      map has a `docs/** (not docs/wiki/)` → vault-keeper row.
- [x] **Agent tools:** `tag-editor-agent` (and the other project agents with `tools: Read, Edit, Grep, Glob, Bash`) had
  no Write tool, so a new file was made with `touch` then Edit (custom tags phase 3 final fix). Closed 2026-12-05:
  every agent that edits has Write; [[code-reviewer]] and [[compose-performance-auditor]] stay read-only
  ([[Lifecycle agents beside module owners]]).
- [x] **[[vault-keeper]] first real run** (added 2026-12-02). Closed 2026-12-05: the first dispatch (recording the
  lifecycle agents) ran with the `obsidian:obsidian-markdown` skill loaded into its context at start, from the
  `skills:` preload, and the vault-only scope held: it wrote only `docs/` notes outside `docs/wiki/`, with Write and
  Edit, and listed the stale lines in `.claude/` sources for the main session instead of editing them.
- [ ] **Slim the module agents' bodies** (added 2026-12-05, [[Lifecycle agents beside module owners]]): the 14 module
  agents in `.claude/agents/` keep long generic tutorials (`audio-engineer.md` about 1,570 lines,
  `compose-animation-agent.md` about 1,380, `compose-performance-auditor.md` about 1,090) with stale
  `app/src/main/java/...` paths and pre-LAN-sync lines. The precedence note under each frontmatter (`CLAUDE.md`,
  `.claude/rules/` and the vault [[Rules]] win) is the stopgap. Rewriting them in the shape of [[kotlin-developer]] is
  option 2's work, deferred.
- [ ] **Two stale skill lines left after the 2026-12-05 fix** (found 2026-12-05, not asked for): the module graph in
  `.claude/skills/setup-modularization/SKILL.md` has no `:core:sync` or `:core:tagio` node, and
  `.claude/skills/release-build/SKILL.md` Step 4 asks for "Critical paths: 100% coverage", which no gate measures.
- [x] **Stale agent lines in sources** (found 2026-12-05; fixed 2026-12-05 at the user's request: test-runner and
  gradle-build-fixer in release-build's Related Agents, the code-reviewer privacy lens in setup-static-analysis, the
  new owners and lifecycle roles in setup-modularization's table, and kotlin-style's checklist scoped to
  `:core:sync` and the release allowlists):
  - `.claude/skills/release-build/SKILL.md:525` names [[test-writer]] "for test verification"; running tests is now
    [[test-runner]]'s job.
  - `.claude/skills/setup-static-analysis/SKILL.md:123` calls the network rule "the `code-reviewer` agent's #1 CRITICAL
    rule"; [[code-reviewer]] now allows network code in [[core-sync]] and has no numbered rules.
  - `.claude/skills/setup-modularization/SKILL.md` § Agent ↔ Module Ownership (lines 197–218) has no `:core:sync`,
    `:core:tagio` or [[kotlin-developer]] row, calls `:core:common` "shared utilities" and gives `:feature:equalizer`
    to ui-builder alone.
  - `.claude/rules/kotlin-style.md` Code Review Checklist (lines 574–578) still says "No network dependencies / No
    internet permission / Works in airplane mode", against [[Privacy first, LAN sync only]] (found by the
    2026-12-05 final review; `.claude/rules` is the user's).
- [ ] **Hooks block**: the compaction hooks live in `.claude/settings.local.json`; move them into the committed
  `.claude/settings.json` if the user wants them shared.

## Moved from CLAUDE.md

### Post-1.0 cuts (deliberate, not defects)

One thing described in this repo's specs was consciously scoped out. If a future prompt flags it as "missing", it is
deferred, not broken; don't build it without an explicit ask:

- **Custom tag system:** deferred during Phase 5, formally cut at v1.0 — **superseded 2026-11-09**: the user asked for
  it and it is being built as [[Custom tags]].

The other three v1.0 cuts (the A–Z fast-scroll index, the centre-weighted tab bar and Folders browsing) were built by
the One UI redesign at the user's request (Phases 2, 4b and 5) and are shipped on `feat/oneui-redesign`.

### What remains (backlog)

- The custom tag system: now in progress as [[Custom tags]] (see In flight).
- **Scroll performance:** on the `pixel6Api31Frames` emulator the Tracks list's frame-duration P90 (with the baseline
  profile) is 96.3 ms against v1.0.0's 70.9 ms (+35.9 %; startup +13.4 %). The final review found no cause in the
  Phase 7 diff; the gap spans the whole redesign (pager, panel, rail, overlay pill). Next step: benchmark 8f4ce3a
  against HEAD and take a system trace of `ScrollBenchmark` (Phase 7 ledger, `benchmarks-v1-vs-phase7.md`).
- **"Unknown" sorts under `#`** in the Artists tab (it is the raw `<unknown>` key that sorts; Phase 7 ruling P9 kept
  it). Sorting it by its display name is a small, separate change.
- [x] Review follow-ups #1–#3 in [[v1.0 release]]: all closed (#2 in redesign Phase 4a; #1 and #3 by [[Per-track artwork]]
  Task 6, 2026-11-08).
- Flaky test: `MusicWidgetContentTest.pausedStateShowsPlay` failed once (`UncompletedCoroutinesError` after 2 s) in a
  full run on 2026-11-09 and passed on re-runs (per-track artwork Task 8 ledger).
- Regenerate the release Baseline Profile (`app/src/release/generated/baselineProfiles/`) before the next release: it
  still lists the deleted album-cache classes (harmless).
- Optional consolidation: move the per-module dispatcher qualifiers into `:core:common` (it holds the library order).
- **Redesign test-hygiene minors** (Phase 7 ruling 7): pure test or doc polish from the phase ledgers, none visible to a
  user. Each entry is in the named ledger under `.superpowers/sdd/<plan>/progress.md` (git-ignored; the summaries below
  are the record once the workspace is gone):

  | Ledger | Items |
  |---|---|
  | Phase 5 (`2026-10-17-oneui-phase5-fast-scroll`) | T1 M1, M2; T2 M3; T3 M1, M2, M4; T4 M1, M6; T5 M3, M6–M9 |
  | 6a (`2026-10-18-oneui-phase6a-details-sheets`) | T1 M1–M6; T2 M2–M6; T3 M1–M5; T4 M1–M3; T5 M2, M4–M7; T6 M1–M5; T7 M1, M2 |
  | 6b (`2026-10-21-oneui-phase6b-search-editors`) | T1 M5; T2 M3–M6; T3 M3–M5; T5 M3; the WhileSubscribed re-record |
  | 6c (`2026-10-22-oneui-phase6c-widget`) | ±15 not pinned as stroked; the preview's `VectorRaster` lint; the ink-mask colour; widget layout values unpinned (M-4); the bar clearance's zero margin |
  | 7, Task 11 and final review | `AddToPlaylistSheetSmokeTest.clickingNewPlaylistRow` is flaky on the Motorola (1 failure in 4 runs, "No compose hierarchies found"); `buildFastScrollSections` throws on a list not in library order instead of degrading (ruling P36); the tag editor and the permission prompt borrow `settingsSectionGap` (now 13 dp) for their own spacing; `checkNoMaterialIcons` has no Gradle-level test of its wiring and also matches comments |
  | 7 (`2026-10-27-oneui-phase7-calibration-release`) | the `minor (deferred)` lines for Tasks 3b, 5 and 6 (EQ card height unpinned, divider tests' coverage, the transport's even-spread fallback below ≈334 dp, the shared `miniPlayerArtGlyph` name, the widget picker preview's old corners, a possible first-frame scrim, the search field's async query round-trip, the search-field overload duplication, `searchFlow` containment details, the trailing-control width edge, rail test polish) |

## Next Steps

1. Commit Phase 7 and merge `feat/oneui-redesign` into `main` (the user's call), then tag the release.
2. Verify the System UI resume card on a stock-Android device (designed for, not yet seen).
3. Triage the backlog above; the custom tag system is a new feature, so treat it as a fresh ask.
