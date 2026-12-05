---
type: concept
summary: "Queue, position, shuffle and repeat are saved in Room and restored paused on the next start."
aliases: ["Persistent playback queue", "Queue restore"]
tags: [playback]
sources: ["[[sources/claude-md]]", "[[sources/queue-restore-spec]]", "[[sources/panel-resume-spec]]"]
updated: 2026-12-05
---
# Playback queue restore

Queue, position, shuffle and repeat are saved in Room and restored paused on the next start.

The queue, current track, position, exact shuffle order and repeat mode are saved in Room (v5 `playback_queue` /
`playback_state`, [[module-core-database]]) and restored, paused, on the next start ([[module-core-media]]). Play from a
headset or Bluetooth resumes them without opening the app. Designed 2026-10-12 ([[queue-restore-spec]]), built as a
side phase of the One UI redesign ([[development-history]]). Why: before it, any process death (an update, a swipe, the
OS) emptied the mini-player.

**Saving** (`QueuePersister`): the queue only when the playlist changes, the state on pause, seek, track and mode
changes and every 10 s while playing; writes are conflated per kind, so a 5,000-track list costs one write; an empty
queue clears the save; nothing is written while the restore is still loading; a final save in `onDestroy` is bounded to
500 ms. A failed write is logged and dropped and never affects playback.

**Restoring** (`RestoreCoordinator`): one shared load, then Applied, Discarded (anything set a queue first, or nothing
was saved) or HandedToResumption. The in-app restore sets the modes, then the items, then `prepare()` and never
`play()`. A Play that arrives while it loads goes to Media3's `onPlaybackResumption`, which takes the same load.
`RestoredShuffleOrder`, registered after `StartFirstShuffleEnforcer`, puts the saved order back. Songs deleted since the
save are dropped and the next survivor in playback order becomes current; a failed load keeps the save.

**Resuming from outside:** `MediaButtonReceiver` starts the service; `MediaButtonStartFallback` covers starts with
nothing to resume, key-UP starts and the notification's delete STOP after a process death, so none crashes or leaves a
stale service.

**The System UI card** ([[panel-resume-spec]], 2026-10-15): `PlaybackService` became a `MediaLibraryService` with no
browsable library, so the System UI can ask for the saved track after a process death. Its metadata request
(`isForPlayback = false`) is read-only through `RestoreCoordinator.peekSaved()`: it never takes the restore, arms the
order or stops the service. The card's Play goes down the same resumption path as a headset Play. The card shows the
white note, never the track's picture ([[per-track-artwork]]).

Storage choice: Room, because DataStore needed a hand-written codec and saved Media3 bundles would restore stale
titles and deleted tracks. Speed and skip silence are settings, kept in [[module-core-datastore]].

## Related
[[claude-md]], [[queue-restore-spec]], [[module-core-database]], [[module-core-media]], [[module-core-data]],
[[module-core-model]], [[module-feature-player]], [[panel-resume-spec]]
Vault: [[Playback and queue]], [[Playback queue restore]], [[Panel resume targets stock Android]], [[One UI has no media resume card]], [[Stock Android is the target platform]]

## Disagreements & open questions
- The System UI resume card after process death is designed for stock Android (AOSP `MediaResumeListener`) and is
  **not yet device-verified**. Samsung One UI never adds new apps to its resume list, so there the card disappears.
- The queue restore spec made a `MediaLibraryService` a non-goal; [[panel-resume-spec]] converted `PlaybackService` to
  one for the card (code: `PlaybackService : MediaLibraryService()`). Resolved; the user's ruling is that stock
  Android is the target (ADR-018), so the One UI gap is a known limitation.
