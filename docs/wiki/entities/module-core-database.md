---
type: entity
summary: "Room: entities, DAOs, migrations and MusicDatabase (schema v9)."
aliases: [":core:database"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase1-plan]]", "[[sources/custom-tags-phase2-plan]]", "[[sources/custom-tags-phase3-plan]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/tag-sync-phase-d-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/queue-restore-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :core:database

Room: entities, DAOs, migrations and MusicDatabase (schema v9).

Room database: entities, DAOs, migrations, `MusicDatabase`. v4 added `songs.folder_path` (`NULL` = not yet scanned,
`''` = the volume root) and `FolderDao`, outside `SongDao`, which is at detekt's interface limit
([[oneui-redesign-spec]] §9.4); v5 added `playback_queue` / `playback_state`
([[playback-queue-restore]]: no foreign key on the queue, so a song deleted since the save comes back from the
`LEFT JOIN` as missing; `PlaybackQueueDao`; [[queue-restore-spec]]); v6 the custom tag lists, per-kind ID counters, song links, `songs.genre` and
`songs.file_tags_read`; v7 `songs.file_tags_generation`, so `CustomTagDao.applyFileTags` writes a background read only
if the row was not reset since it was queried ([[custom-tags]]); v8 the tag sync state (`TagSyncStateEntity`) and the
per-song file-update queue (`SyncFileUpdateEntity`); v9 a hash of the lists last synced ([[module-core-sync]];
`MusicDatabase` `version = 9`). Its Hilt `DatabaseModule` lives here.

- **Owner:** data-layer-agent ([[agent-module-ownership]]).
- **Artwork:** the `artwork_uri` column is still written but ignored on read; the per-track value is derived in
  `SongEntity.toDomain()` ([[per-track-artwork]]).
- **Custom tags phase 3:** `CustomTagDao` gains entry delete, list replacement (links kept, counters only rise), link
  counts, and `insertNew` returning null when full; no schema change, still v7 ([[custom-tags-phase3-plan]]).
- **Custom tags phase 4:** a flow of every song–tag link, unknown IDs included; no schema change ([[custom-tags-phase4-plan]]).
- **Tag sync, v8** ([[tag-sync-phase-b-plan]]): `tag_sync_state` (one row: revision, last synced time, new count) and
  `sync_file_updates` (one row per song: per-kind removed and added ID lists, cascading when the song leaves the
  library). `TagSyncDao.applySync` writes lists, counters (only rising), state and queue in one transaction, and only
  if the current lists equal the ones sent ([[tag-sync]]).
- **Tag sync, phase C** ([[tag-sync-phase-c-plan]]): `completeFileUpdate` deletes a queue row only if it is unchanged
  since it was read; a damaged row is dropped with a warning instead of throwing. No schema change.
- **Tag sync, v9** ([[tag-sync-phase-d-plan]]): one nullable column, `tag_sync_state.lists_hash` (`MIGRATION_8_9`), the
  hash of the lists the last applied sync stored.

## Related
[[claude-md]], [[ownership-map]], [[playback-queue-restore]], [[agent-module-ownership]], [[per-track-artwork]], [[module-core-sync]], [[tag-sync]], [[oneui-redesign-spec]], [[queue-restore-spec]]
Vault: [[core-database]], [[Database Schema]], [[Search uses LIKE, not FTS4]]
