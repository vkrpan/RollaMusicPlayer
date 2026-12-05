---
type: entity
summary: "Model-aware shared composables: song rows, album cards, list rows, the song options sheet."
aliases: [":core:ui"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase2-plan]]", "[[sources/custom-tags-phase3-plan]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :core:ui

Model-aware shared composables: song rows, album cards, list rows, the song options sheet.

Composables that know the models: `SongListItem`, `AlbumRow`/`ArtistRow`/`FolderRow`/`PlaylistRow`, `AlbumCard`,
`FeatureCard`, `DetailArtworkHeader`, `SongOptionsHost`, `SongSelectionState`. Built from [[module-core-designsystem]].

- **Owner:** ui-builder ([[agent-module-ownership]]).
- **Row anatomy** ([[oneui-redesign-spec]] §8.1): `SongListItem` is `listRowHeight` with a 48 dp thumbnail at
  `listThumbStart`, text at `listTextStart`, a ⋮ and an `InsetDivider` between rows only (a list's last row draws
  none); `ArtistRow` has a round avatar and "N albums, M tracks"; `FolderRow` carries a `FolderBadge`;
  `FeatureCard` is 143 dp with a centred label and count; `SongSelectionState` drives Tracks selection mode.
- Groups (albums, artists, folders) draw the placeholder; song rows draw the track's own picture
  ([[per-track-artwork]]).
- **Custom tags** (`customtags/`): the stateless `CustomTagPickerSheet` (Tags | Subtags tabs, search, "New tag",
  checklist), `CustomTagRows` (chips that wrap; disabled rows announce why) and `CustomTagNameDialog`; the picker's pure
  state and accent-insensitive search ([[custom-tags]]).
- **Custom tags phase 3:** `CustomTagPickerSheet.onManageClick` shows a "Manage tags" link; the name dialog takes a
  title and confirm label for rename ([[custom-tags-phase3-plan]]).
- **Custom tags phase 4:** `SongListItem` shows tag chips from `LocalSongCustomTags`; `SongCustomTagChips` ([[custom-tags-phase4-plan]]).

## Related
[[claude-md]], [[ownership-map]], [[module-core-designsystem]], [[agent-module-ownership]], [[per-track-artwork]], [[oneui-redesign-spec]], [[per-track-artwork-spec]]
Vault: [[core-ui]], [[Albums, artists and folders show the placeholder]], [[Unknown artists show as Unknown]]
