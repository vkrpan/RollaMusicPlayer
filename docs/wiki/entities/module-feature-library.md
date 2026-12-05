---
type: entity
summary: "Home tabs Tracks, Albums, Artists and Folders, and the Album, Artist and Folder detail screens."
aliases: [":feature:library"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :feature:library

Home tabs Tracks, Albums, Artists and Folders, and the Album, Artist and Folder detail screens.

The Tracks, Albums, Artists and Folders tabs (no Genres) and the Album, Artist and Folder detail screens. Album rows
show each track's picture instead of its number ([[per-track-artwork]]).

- **Owners:** ui-builder + viewmodel-architect ([[agent-module-ownership]]).
- **Custom tags phase 4:** the Tracks tab's Search button opens Find tracks ([[custom-tags-phase4-plan]]).
- **Tabs** ([[oneui-redesign-spec]] §8.2): Tracks (`SortHeader` with real Shuffle and Play, rows, the A–Z rail,
  selection and the options sheet), Albums (a two-column grid of `AlbumCard`s, no rail), Artists and Folders (rows and
  the rail). Each tab has its own ViewModel; lists follow the library order ([[module-core-common]]).
- **Folders** (Phase 4b): the Folders tab lists every folder that directly holds tracks, by display name;
  `FolderDetail(folderPath)` lists the songs directly in it (`""` is the volume root, shown as "Internal
  storage"). Two volumes with the same relative path merge (a known limitation).
- **Detail screens** (§8.7): `DetailArtworkHeader`, a static sort label that names the real order (Album "Track
  number", Artist "Album"), Shuffle and Play disabled while empty, every row's ⋮ opening `SongOptionsHost`.
  ArtistDetail keeps an album strip. Their artwork is the placeholder ([[per-track-artwork-spec]]).

## Related
[[claude-md]], [[ownership-map]], [[per-track-artwork]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[feature-library]], [[Home and library]], [[One library order]], [[Artists are identified by name]]
