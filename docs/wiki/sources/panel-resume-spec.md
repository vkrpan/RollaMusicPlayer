---
type: source
summary: "The panel resume design: PlaybackService becomes a MediaLibraryService with no library, and the System UI's metadata request (isForPlayback = false) is read-only, so the media card can resume the saved queue after process death; not delivered on One UI."
aliases: ["2026-10-15-panel-resume-design", "panel resume design", "System UI panel resume"]
tags: [source, playback, spec]
sources: []
updated: 2026-12-05
---
# System UI panel resume — design (spec)

The panel resume design: PlaybackService becomes a MediaLibraryService with no library, and the System UI's metadata
request (isForPlayback = false) is read-only, so the media card can resume the saved queue after process death; not
delivered on One UI.

Raw source: `docs/superpowers/specs/2026-10-15-panel-resume-design.md`; approach approved 2026-10-14, spec approved and
implemented 2026-10-15 on `feat/oneui-redesign`, final review 2026-10-17. It follows [[queue-restore-spec]] (whose
ruling P7 it answers) and the Media3 1.11.1 upgrade (`docs/superpowers/specs/2026-10-14-media3-upgrade-design.md`, not
ingested); its plan is `docs/superpowers/plans/2026-10-15-panel-resume.md` (not ingested). Vault decision: ADR-018
"Panel resume targets stock Android" ([[playback-queue-restore]]).

**Goal (§1–§2):** after the process dies while paused, a Rolla Music card stays in the notification panel with the
saved track, and its Play resumes the saved queue (track, position, order, modes) without opening the app. The
System UI's metadata request must never change playback state; every existing behaviour (in-app restore, headset Play,
notification, widget, the P8 one-restart-per-kill watch) holds; no other app gains anything and the manifest gains no
permission.

**Non-goals (§3):** a browsable library for Android Auto, Wear, Assistant or any app (`onGetLibraryRoot` keeps Media3's
`ERROR_NOT_SUPPORTED`); acting at boot; changing the restore, persister or saved data; changing device settings;
raising `targetSdk` or `minSdk`.

**Background (§4):** only a `MediaLibrarySession` answers the System UI's recent-root request (when `MediaButtonReceiver`
is declared); for the card, Media3 calls `onPlaybackResumption(isForPlayback = false)` while the player is idle; the
card's Play reaches `onPlaybackResumption(isForPlayback = true)`, the same path as headset Play. The old callback
treated every resumption as a Play (hand-over, arming the order, the media-button fallback), which a metadata request
must not do.

**Design (§5):**
- `PlaybackService : MediaLibraryService()` with a `MediaLibrarySession`; plain `MediaController`s (the app, the widget)
  connect unchanged ([[module-core-media]]).
- The service's intent filter gains `androidx.media3.session.MediaLibraryService` and
  `android.media.browse.MediaBrowserService`; nothing else in the manifest changes.
- `PlaybackSessionCallback.onPlaybackResumption` branches on `isForPlayback`: `true` is unchanged; `false` reads through
  the new `RestoreCoordinator.peekSaved()` (shares the first load without settling it, or reads again once settled) and
  only returns items, failing the future when nothing is saved.
- A System UI bind is not a start, so `MediaButtonStartFallback` (P6, P8) does not apply.

**Tests (§7):** Robolectric with a real `MediaLibrarySession` (the read-only branch, nothing saved, `true` unchanged,
the manifest actions, `peekSaved`), each mutation proved RED; a device walk on the SM-S901B.

**Device result (§10, 2026-10-15):** One UI does not deliver the card (its System UI lacks AOSP's
`MediaResumeListener` and never bound the service), so criteria 1–2 fail on the device while 3 and 4 hold; K1 (a
bind/destroy cycle) was never exercised. The user kept the design as the standard, stock-Android mechanism. A possible
boot race on stock Android (an untitled placeholder item) is recorded, not fixed. The final review found every metadata
request failing (Media3's `verifyMediaItem` rejects items without the browsable and playable flags), fixed with
`asPlayableLeaf()`.

## Mentions
[[playback-queue-restore]], [[module-core-media]], [[module-core-database]], [[module-feature-widget]],
[[per-track-artwork]], [[offline-privacy-architecture]], [[development-history]], [[queue-restore-spec]]

## Related
[[queue-restore-spec]], [[playback-queue-restore]], [[claude-md]]

## Disagreements & open questions
- §6 says the card's artwork is the MediaStore album-art URI. The code differs: the metadata request's start item
  carries the white-note placeholder as PNG bytes (Media3's legacy browse path decodes only `artworkData`), and never
  the track's own picture (per-track artwork rulings P12 and P14, user decision 2026-11-08;
  `PlaybackSessionCallback.kt`, ADR-018). Code wins ([[per-track-artwork]]).
- §3 "Room stays at version 5" was true then; the schema is v9 today ([[module-core-database]]).
- Open: the card is not verified on a stock-Android device, and the Samsung alternative spike named in §10 (an own
  resume notification) has no recorded outcome in the vault.
