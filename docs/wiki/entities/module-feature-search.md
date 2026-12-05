---
type: entity
summary: "Local search across songs, albums and artists (substring match over Room)."
aliases: [":feature:search"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/oneui-redesign-spec]]"]
updated: 2026-12-05
---
# :feature:search

Local search across songs, albums and artists (substring match over Room).

Grouped local search (songs, albums, artists), a substring `LIKE` match over Room; recent searches live in
[[module-core-datastore]]. Local only: no online lookups ([[offline-privacy-architecture]]).

- **Owners:** ui-builder + viewmodel-architect ([[agent-module-ownership]]).
- **Look** ([[oneui-redesign-spec]] §8.7): no Scaffold; a search bar with `OneUiSearchField`, then a `ContentPanel`;
  "Tracks", "Albums" and "Artists" sections (a track tap plays the results from it); recent searches with a
  per-query remove; the screen pads by the keyboard and every list by `homeListBottomPadding()`.
- **Find tracks (custom tags phase 4):** the filter screen and its ViewModel, separate from the quick search ([[custom-tags-phase4-plan]]).

## Related
[[claude-md]], [[ownership-map]], [[module-core-datastore]], [[offline-privacy-architecture]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[feature-search]], [[Search]], [[Search uses LIKE, not FTS4]]
