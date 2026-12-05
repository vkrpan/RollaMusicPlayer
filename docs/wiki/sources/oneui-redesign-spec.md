---
type: source
summary: "The approved One UI redesign spec: user decisions, colour/type/shape/dimension tokens, the component kit, the Home shell, every screen, folders, the A–Z rail, the queue sheet, the widget, calibration and phases 1–7."
aliases: ["2026-10-06-oneui-redesign-design", "One UI redesign spec", "redesign spec"]
tags: [source, design, ui, spec]
sources: []
updated: 2026-12-05
---
# One UI redesign — design (spec)

The approved One UI redesign spec: user decisions, colour/type/shape/dimension tokens, the component kit, the Home
shell, every screen, folders, the A–Z rail, the queue sheet, the widget, calibration and phases 1–7.

Raw source: `docs/superpowers/specs/2026-10-06-oneui-redesign-design.md`; approved by the user 2026-10-06 on
`feat/oneui-redesign`; reference: Samsung Music screenshots and `docs/design/oneui-measurements.md`. It is a living
contract: phase rulings (4a–7), the 2026-10-31 calibration and later work (custom tags phase 4, tag sync phase B) amend
it in place. `.claude/rules/ui-style-guide.md` names its tokens and points here for values; the spec wins where they
differ ([[one-ui-design-system]]).

**Success (§1):** every screen with a reference passes calibration (±2 dp, token colours or documented AA
substitutes); screens without one use only tokens and the kit; the three formerly cut features ship (tab bar, Folders,
A–Z rail); no dead controls; every gate green and WCAG AA for every text pairing.

**User decisions (§2, binding):** tokens and kit first, then screens, then tabs; "Tracks" in the UI, `Song` in code
([[song-not-track]]); the widget keeps ±15 s; custom thin-stroke icons, not Material; accent `#2F6FF0` (4.51:1 with
white) instead of the screenshot's `#377AFF` (3.9:1); calibration over adb on the reference phone; a real queue sheet;
title "Rolla Music", never Samsung branding; EQ columns (28.7 dp) and the A–Z rail (30 dp) accepted under 48 dp;
"Equaliser" in the UI, `Equalizer*` in code; the system font; agents on Opus; commits only on request.

**Non-goals (§3):** settings rows that exist only in the screenshots, cast, a sort menu, palette-from-artwork colour,
queue reorder or removal, telling SD-card volumes apart, calibrating the light theme.

**Contents:**
- §4 module map; §5 tokens: Material roles plus semantic extensions (`accentText`, `destructiveText`, `labelSecondary`,
  `miniPlayerContainer`, `nowPlayingGradient`, tag chip colours …), type styles (`songTitle`, `tabSelected`,
  `fingerprint` the only monospace one), shapes, `RollaDimens` with calibrated rows, derived layout tokens and the two
  touch-target exceptions, `RollaIcons` ([[module-core-designsystem]]).
- §6 the kit: `OneUiTopBar`, `OneUiTabRow`, `ContentPanel`, `SortHeader`, `CircleIconButton`, `FastScrollRail` /
  `FastScrollContainer`, sliders, `OneUiSwitch`, `OneUiCheckbox`, `PillChip`, tag chips, `ArtworkPlaceholder`,
  sheets, dialogs, fields, pill buttons, menus.
- §7 Home shell: `Home` start destination, `Library`/`Playlists` routes and the bottom nav removed, `FolderDetail`;
  the six-tab pager starting on Tracks; selection mode; the permission gate in a `ContentPanel`; the mini-player as an
  overlay padded through `LocalMiniPlayerInset` / `homeListBottomPadding()`; inset ownership ([[module-app]]).
- §8 screens: shared rows ([[module-core-ui]]), tabs, mini-player and Now Playing ([[module-feature-player]]),
  Equaliser ([[module-feature-equalizer]]), Settings ([[module-feature-settings]]), Search ([[module-feature-search]]),
  detail screens ([[module-feature-library]], [[module-feature-playlists]]), the tag editors
  ([[module-feature-tageditor]]), sheets, dialogs, menus.
- §9 data: the library order (§9.0, `indexLetter` + ROOT `Collator` at PRIMARY, sorted in Kotlin on the default
  dispatcher) ([[module-core-common]], [[module-core-data]]); album, artist and favourite queries; Folders with Room
  v3→v4 `folder_path`, `FolderPaths`, the indexer backfill, `FolderDao` and `FolderRepository`
  ([[module-core-database]], [[module-core-model]]).
- §10 the A–Z rail; §11 the queue (`QueueItem`, `QueueState` in playback order, `skipToQueueIndex`, the sheet)
  ([[module-core-media]]); §12 six dead controls fixed; §13 the widget ([[module-feature-widget]]); §14 calibration
  over adb; §15 tests and gates; §16 docs; §17 phases 1–7 with owner agents; §18 risks.

## Mentions
[[one-ui-design-system]], [[module-core-designsystem]], [[module-core-ui]], [[module-app]], [[module-feature-library]],
[[module-feature-playlists]], [[module-feature-player]], [[module-feature-equalizer]], [[module-feature-settings]],
[[module-feature-search]], [[module-feature-tageditor]], [[module-feature-widget]], [[module-core-media]],
[[module-core-database]], [[module-core-data]], [[module-core-model]], [[module-core-common]], [[module-baselineprofile]],
[[song-not-track]], [[offline-privacy-architecture]], [[per-track-artwork]], [[custom-tags]], [[tag-sync]],
[[development-history]], [[agent-module-ownership]]

## Related
[[one-ui-design-system]], [[queue-restore-spec]], [[per-track-artwork-spec]], [[claude-md]]

## Disagreements & open questions
- §9.1, §9.2 and §9.4 give albums the album artwork URI, add `Artist.artworkUri` (first album's cover) and
  `Folder.artworkUri`, and §8.1 shows a folder's first song's art. [[per-track-artwork-spec]] dropped all of these;
  the code's `Artist` and `Folder` have no artwork field. Code wins ([[per-track-artwork]]).
- §11 calls `QueueSheet` "a `ModalBottomSheet`"; §8.7 and the code (`QueueSheet.kt`) use `OneUiBottomSheet`.
- §8.5 writes `TextButton("Save as preset")`; the code uses `OneUiTextButton`, shown in the Custom state only.
- §1 and §15 name a "no-INTERNET" release check, `checkReleaseManifestNoInternet`. Tag sync replaced it with
  `checkReleaseManifestPermissions`, whose allowlist includes `INTERNET` (`app/build.gradle.kts`;
  [[offline-privacy-architecture]]). The §3 "the app is offline" wording is likewise superseded by LAN sync only.
