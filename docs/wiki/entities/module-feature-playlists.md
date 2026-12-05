---
type: entity
summary: "Favourites and Playlists tabs, playlist detail, smart playlists and reordering."
aliases: [":feature:playlists"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :feature:playlists

Favourites and Playlists tabs, playlist detail, smart playlists and reordering.

The Favourites and Playlists tabs, playlist detail, smart playlists and reordering. Playlist cards preview the first
four tracks' own pictures ([[per-track-artwork]]).

- **Owners:** ui-builder + viewmodel-architect ([[agent-module-ownership]]).
- **Tabs** ([[oneui-redesign-spec]] §8.2): Favourites like Tracks over favourite songs; Playlists starts with a row
  of feature cards (Recently added · Most played · Recently played · Favourite tracks), then user playlists with the
  A–Z rail, which starts below the cards. PlaylistDetail keeps drag-reorder, a ⋮ with Rename and Delete for user
  playlists, and "Remove from playlist" in the options sheet.

## Related
[[claude-md]], [[ownership-map]], [[per-track-artwork]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[feature-playlists]], [[Playlists]]
