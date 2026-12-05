---
type: entity
summary: "Media3 playback: PlaybackService, MediaSession, the queue, queue restore and the equaliser effect."
aliases: [":core:media"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/oneui-redesign-spec]]", "[[sources/queue-restore-spec]]", "[[sources/per-track-artwork-spec]]", "[[sources/panel-resume-spec]]"]
updated: 2026-12-05
---
# :core:media

Media3 playback: PlaybackService, MediaSession, the queue, queue restore and the equaliser effect.

Media3 1.11.1: `PlaybackService` (a `MediaLibraryService`), `MediaSession`, `PlaybackController`, the queue
(`QueueState`/`QueuePublisher`), queue save/restore ([[playback-queue-restore]]), the audio session and the
equaliser effect. `SongArtworkBitmapLoader` gives the notification, lock screen and media card each track's own
picture ([[per-track-artwork]]).

- **Owners:** audio-engineer (playback), equalizer-agent (`equalizer/**`) ([[agent-module-ownership]]).
- **Queue** ([[oneui-redesign-spec]] §11): `QueueState` lists items in playback order (the timeline walked with
  shuffle when on), updated on the main thread; `PlaybackController.skipToQueueIndex`; the mapping is a pure,
  unit-tested function.
- **Queue restore** ([[queue-restore-spec]]): `QueuePersister` (conflated writes, a bounded `saveFinal()`),
  `RestoreCoordinator` (one shared load), `RestoredShuffleOrder` (registered after `StartFirstShuffleEnforcer`),
  `PlaybackSessionCallback.onPlaybackResumption`, `MediaButtonReceiver` in the manifest and
  `MediaButtonStartFallback` for media-button starts with nothing to play.
- **Panel resume** ([[panel-resume-spec]]): the session is a `MediaLibrarySession` that overrides no library method
  (Media3 refuses every browse; it serves only the System UI's recent root); the manifest's service filter adds the
  `MediaLibraryService` and `MediaBrowserService` actions. `PlaybackSessionCallback` branches on `isForPlayback`: a
  metadata request reads through `RestoreCoordinator.peekSaved()`, returns `asPlayableLeaf()` items with the white-note
  bytes on the start item, and changes nothing.
- **Artwork** ([[per-track-artwork-spec]]): the session's `BitmapLoader` resolves the per-track value through the
  same cache; a track with no picture gets a bitmap of the white note.
- Never depends on [[module-feature-widget]]; the widget is updated through the `PlaybackUpdateHook` seam.

## Related
[[claude-md]], [[ownership-map]], [[playback-queue-restore]], [[per-track-artwork]], [[agent-module-ownership]], [[module-feature-widget]], [[oneui-redesign-spec]], [[queue-restore-spec]], [[panel-resume-spec]]
Vault: [[core-media]], [[Playback and queue]], [[Playback queue restore]], [[Panel resume targets stock Android]], [[Media3 1.11 upgrade]], [[One UI has no media resume card]], [[Media3 playback]], [[Seed Media3 shuffle in tests]]
