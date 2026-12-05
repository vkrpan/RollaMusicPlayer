---
type: source
summary: "The queue restore design: save queue, position, exact shuffle order and repeat in Room v5, restore paused, resume from a headset; with the 2026-10-13 implementation rulings R1–R9 and P1–P8."
aliases: ["2026-10-12-queue-restore-design", "queue restore design"]
tags: [source, playback, spec]
sources: []
updated: 2026-12-05
---
# Queue restore — design (spec)

The queue restore design: save queue, position, exact shuffle order and repeat in Room v5, restore paused, resume from
a headset; with the 2026-10-13 implementation rulings R1–R9 and P1–P8.

Raw source: `docs/superpowers/specs/2026-10-12-queue-restore-design.md`; approved 2026-10-12, amended 2026-10-13 by
its rulings (§12) and re-verified against Media3 1.11.1 on 2026-10-15. A side phase on `feat/oneui-redesign` between
redesign Phases 4b and 5 ([[playback-queue-restore]]).

**Problem (§1):** the queue lived only in ExoPlayer; a process death (an `install -r`, a swipe, the OS) lost it, while
`CLAUDE.md` claimed persistent playback state.

**Success (§2):** after the process dies, the mini-player shows the last track paused at the saved position (within
about 10 s), the queue sheet shows the same order including the exact shuffle, shuffle and repeat are kept, Play
continues, and a headset or Bluetooth Play resumes without opening the app. The app never starts playing by itself.

**Decisions (§3):** full state; resume from outside via `MediaButtonReceiver` + `onPlaybackResumption`; saves on pause,
seek, track, queue and mode changes plus every 10 s while playing; Room v5 (DataStore rejected: a hand-written codec;
saving Media3 bundles rejected: stale titles and deleted tracks).

**Design:**
- §5 data: `playback_queue` (`slot`, `song_id`, `shuffle_rank`; no foreign key, R2) and the one-row `playback_state`,
  `MIGRATION_4_5`; a new `PlaybackQueueDao` (`replaceQueue`, `loadSnapshot` in one transaction, a `LEFT JOIN` that
  reports missing songs); `SavedPlayback` and `PlaybackStateRepository` with the pure `restoredPlayback`
  ([[module-core-database]], [[module-core-data]], [[module-core-model]]).
- §6 save: `QueuePersister`, a listener writing per kind with conflation, the queue only on `PLAYLIST_CHANGED` (P2),
  clear on an empty timeline, nothing while the restore is loading, a dirty flag after a failed queue write, and a
  `saveFinal()` in `onDestroy` bounded to 500 ms under a write mutex (R7, P3, P4) ([[module-core-media]]).
- §7 restore: one `RestoreCoordinator` load shared by the in-app restore and resumption (Loading → Applied, Discarded
  or HandedToResumption; the user's action wins); order arm → repeat → shuffle → items → `prepare()`, never `play()`
  (R3); a Play during loading reaches `onPlaybackResumption` (R1, no gate); missing songs renumbered with the next
  survivor in playback order; `RestoredShuffleOrder`, registered after `StartFirstShuffleEnforcer`, keeps the saved
  order; `MediaButtonStartFallback` for starts with nothing to resume (P6) and for key-UP and notification-delete STOP
  starts (final review I2, P8).
- §8 errors: a failed load is logged and not cleared (P1); a failed save is dropped.
- §9 tests, with mutations proved RED, and a device acceptance on the SM-S901B.

## Mentions
[[playback-queue-restore]], [[module-core-media]], [[module-core-database]], [[module-core-data]],
[[module-core-model]], [[module-feature-player]], [[module-feature-widget]], [[offline-privacy-architecture]],
[[song-not-track]], [[one-ui-design-system]], [[development-history]]

## Related
[[playback-queue-restore]], [[oneui-redesign-spec]], [[claude-md]]

## Disagreements & open questions
- §4 makes converting `PlaybackService` to a `MediaLibraryService` a non-goal, and P7 records that the System UI card
  therefore does not resume after process death. The later panel-resume project
  (`docs/superpowers/specs/2026-10-15-panel-resume-design.md`, not yet ingested) made that conversion: the code has
  `PlaybackService : MediaLibraryService()`. Code wins; the card is still not device-verified, and One UI never
  delivers it.
- §11 pins Media3 1.4.1 and Room 2.6.1; the catalog now has Media3 1.11.1 (the rulings were re-checked against it) and
  Room 2.8.5.
