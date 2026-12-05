---
type: concept
summary: "Every track shows its own embedded picture; albums, artists and folders show the placeholder."
aliases: ["Track artwork", "SongArtworkCache"]
tags: [feature, artwork]
sources: ["[[sources/claude-md]]", "[[sources/per-track-artwork-spec]]", "[[sources/panel-resume-spec]]"]
updated: 2026-12-05
---
# Per-track artwork

Every track shows its own embedded picture; albums, artists and folders show the placeholder.

Committed `e129f3e` (2026-11-09) on `feat/oneui-redesign` and device-verified ([[claude-md]], [[per-track-artwork-spec]]).

**Why:** the app showed MediaStore's per-album cover, so untagged tracks (filed under an album named after their
folder) shared one picture, a picture saved into one file appeared on the whole album, and a saved picture did not show
after Save. The user wanted the picture inside the file itself. Probes on the Motorola showed each file had its own
cover while the album URI returned one per album.

**How it works:**
- `Song.artworkUri` is `rolla-artwork://song/{id}?v={dateModified}`, derived at read time in `SongEntity.toDomain()`;
  the stored column is ignored ([[module-core-database]]).
- `SongArtworkCache` in [[module-core-data]] reads each file's own picture once (`getEmbeddedPicture()`), downscaled,
  per song id, and remembers "no picture" too, so a list bind never reopens the file.
- One cache serves every surface: the Coil interceptor ([[module-app]]), the widget loader ([[module-feature-widget]])
  and `SongArtworkBitmapLoader` for the notification, lock screen and media card ([[module-core-media]]).
- No picture → the white note, never another track's picture. The stock-Android resume card always shows the white
  note (user decision, 2026-11-08): the System UI's metadata request gets the placeholder as PNG bytes, so a picture
  the user set never leaves the app through the recent root ([[panel-resume-spec]], ADR-018).
- Albums, artists and folders always show the placeholder; the models carry no picture ([[module-core-model]],
  [[module-core-ui]]). Album page rows show each track's picture instead of its number ([[module-feature-library]]);
  playlist feature cards collage the first four tracks ([[module-feature-playlists]]).

**Editing:** Edit tags has Change and Remove artwork (`TagWriter.removeArtwork`); the Tracks tab's selection ⋮ sets or
removes artwork on many files with one consent prompt, reporting "K of N" and keeping only failures selected
(`SelectionArtworkViewModel`, [[module-feature-tageditor]]). MP3, FLAC and M4A only. After a save `TagSaveFinalizer`
drops the saved tracks' cache entries before refreshing playback, so every screen changes at once; Settings → Rescan
clears the whole cache for changes made by other apps ([[module-feature-settings]]).

**Anti-goals:** a picture that is not in the track's own file; slower list scrolling.

## Related
[[claude-md]], [[per-track-artwork-spec]], [[module-core-data]], [[module-feature-player]], [[module-core-media]],
[[module-feature-widget]], [[module-core-ui]], [[module-feature-library]], [[module-feature-tageditor]],
[[one-ui-design-system]], [[panel-resume-spec]]
Vault: [[Per-track artwork]], [[Artwork comes from the track's own file]], [[Albums, artists and folders show the placeholder]], [[Set artwork for many tracks from the selection menu]], [[Untagged tracks share a MediaStore album]]

## Disagreements & open questions
- The [[oneui-redesign-spec]] still describes album, artist and folder artwork (§8.1, §9); this feature removed it.
  Code wins.
