---
type: source
summary: "The per-track artwork design: each track shows the picture inside its own file, groups show the placeholder, Remove artwork and many-file Set/Remove, a per-track cache with negative entries."
aliases: ["2026-11-08-per-track-artwork-design", "per-track artwork design"]
tags: [source, artwork, spec]
sources: []
updated: 2026-12-05
---
# Per-track artwork — design (spec)

The per-track artwork design: each track shows the picture inside its own file, groups show the placeholder, Remove
artwork and many-file Set/Remove, a per-track cache with negative entries.

Raw source: `docs/superpowers/specs/2026-11-08-per-track-artwork-design.md` (draft for review, then approved and built;
committed `e129f3e` on `feat/oneui-redesign`, 2026-11-09) ([[per-track-artwork]]).

**Intent (§1):** the app showed Android's per-album cover, so untagged tracks (filed under an album named after their
folder) shared one picture, a picture saved into one file spread to the whole album, and a saved picture did not show
after Save. The user: "I want artwork to be saved to the audio file itself, not the album Android links it to."

**Evidence (§2):** read-only probes on the Motorola edge 70 (API 36): four tracks in two MediaStore albums each hold
their own embedded front cover, while `…/audio/albumart/{albumId}` returns one picture per album.

**Goals (§3):** the track's own picture everywhere a track appears (lists, Search, queue, mini-player, Now Playing,
notification, lock screen, widget); no picture → the white note, including Media3's surfaces; album page rows show
pictures instead of track numbers; albums, artists and folders always the placeholder; Remove artwork in Edit tags
(hidden when nothing shows); the Tracks tab selection ⋮ with Set artwork and Remove artwork (confirm dialog); changes
visible at once; existing libraries fix themselves; playlist feature cards keep a four-tile collage of the first four
tracks; MP3, FLAC and M4A only, other formats hide the buttons and count as not written.

**Non-goals and anti-goals (§4):** no artwork in the batch editor screen; no folder images or online artwork; never a
picture that is not in the track's own file; no slower list scrolling.

**Decisions (§5):** read with `MediaMetadataRetriever.getEmbeddedPicture()`, downscaled, cached per song id with
negative entries, atomic rename and an eviction budget; `Song.artworkUri` stays a string but per track, resolved by the
Coil interceptor, the widget loader and a Media3 `BitmapLoader`; groups lose their picture; `TagSaveFinalizer` drops
saved tracks' entries before refreshing playback, and consumers holding bitmaps reload; Rescan clears the cache; many-
file writes in a ViewModel with one consent prompt, one file at a time, "K of N" results keeping only failures selected;
a new `TagWriter.removeArtwork`.

## Mentions
[[per-track-artwork]], [[module-core-data]], [[module-core-media]], [[module-core-model]], [[module-core-database]],
[[module-core-ui]], [[module-feature-tageditor]], [[module-feature-library]], [[module-feature-playlists]],
[[module-feature-player]], [[module-feature-widget]], [[module-feature-settings]], [[module-app]],
[[one-ui-design-system]], [[offline-privacy-architecture]]

## Related
[[per-track-artwork]], [[oneui-redesign-spec]], [[claude-md]]

## Disagreements & open questions
- §5.4 leaves "a Room v5→v6 migration or deriving the value at read time" to the builder. The code derives it at read
  time (`SongEntity.toDomain()`, `rolla-artwork://song/{id}?v={dateModified}`; the stored column is ignored), and Room
  v6 went to [[custom-tags]] instead.
- §4 says "the app stays offline"; since 2026-11-15 the rule is LAN sync only, which does not touch artwork
  ([[offline-privacy-architecture]]).
