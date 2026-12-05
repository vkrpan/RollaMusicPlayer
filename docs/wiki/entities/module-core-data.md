---
type: entity
summary: "Repositories, the MediaStore scanner and the per-track artwork cache."
aliases: [":core:data"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase1-plan]]", "[[sources/custom-tags-phase2-plan]]", "[[sources/custom-tags-phase3-plan]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/tag-sync-phase-d-plan]]"]
updated: 2026-12-05
---
# :core:data

Repositories, the MediaStore scanner and the per-track artwork cache.

Repositories, the MediaStore scanner (`MediaScanner`, `LibraryIndexer`: incremental sync, mutex-serialised manual
rescan) and `SongArtworkCache`, the per-track artwork disk cache ([[per-track-artwork]]).

- **Custom tags:** `FileTagPass` reads `ROLLA_TAGS` and the genre from unread files in batches of 50, in the
  background (requested after the MediaStore diff, coalesced, never blocking or crashing), applying a read only if the
  row's generation still matches; `SongFileSource` reads a file in place or through a cache copy;
  `CustomTagRepository` creates, renames and observes the lists and a song's IDs ([[custom-tags]],
  [[module-core-tagio]]).

- **Owners:** data-layer-agent (repositories, cache), media-scanning-agent (`scanner/**`)
  ([[agent-module-ownership]]).
- **Cross-feature flows** go through here or through navigation, never feature to feature
  ([[multi-module-architecture]]).
- **Custom tags phase 3:** `CustomTagRepository` gains delete, link counts, export, import preview/apply (with
  `ImportClash.songCount`) and `reserveIds` ([[custom-tags-phase3-plan]]).
- **Custom tags phase 4:** the song-to-tags map and `SongFinder` (in-memory AND filter, library order) ([[custom-tags-phase4-plan]]).
- **Tag sync:** `TagSyncRepository` (`TagSyncRepositoryImpl`) holds the sync state, applies a sync result and keeps the
  per-song file-update queue; [[module-core-sync]]'s `TagSyncEngine` calls it and `CustomTagRepository.exportLists`
  ([[tag-sync]]).
  - Phase B ([[tag-sync-phase-b-plan]]): `applySyncResult` validates the merged lists like an import, plans the
    per-song diffs and returns `Applied(newCount)`, `ListsChanged` or `InvalidLists`; `clearSyncState` keeps the queue.
  - Phase C ([[tag-sync-phase-c-plan]]): `pendingFileUpdates()` and `completeFileUpdate()` (compare-and-swap);
    `Applied` reports `queuedSongs`.
  - Phase D ([[tag-sync-phase-d-plan]]): `hasUnsyncedListChanges()`, a SHA-256 of the stored lists against the one the
    last sync saved.

## Related
[[claude-md]], [[ownership-map]], [[per-track-artwork]], [[agent-module-ownership]], [[multi-module-architecture]], [[module-core-sync]], [[tag-sync]]
