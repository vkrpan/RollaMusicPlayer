---
type: module
status: active
gradle: ":core:database"
code: "core/database"
owners: ["[[data-layer-agent]]"]
tags: [module]
related: ["[[Modules]]", "[[Playback and queue]]", "[[Playlists]]", "[[Search]]", "[[Playback queue restore]]", "[[Search uses LIKE, not FTS4]]"]
---

# core-database

`:core:database` — Room: entities, DAOs, migrations, `MusicDatabase` (v5). All migrations are in one `ALL_MIGRATIONS` list that `MigrationTest` replays. v2 playlists, v3 equaliser presets, v4 `songs.folder_path`, v5 the playback queue.

- **Owner agent(s):** [[data-layer-agent]]
- **Features:** [[Playback and queue]], [[Playlists]], [[Search]], [[Per-track artwork]]
- **Decisions and rules:** [[Playback queue restore]], [[Search uses LIKE, not FTS4]],
  [[Artwork comes from the track's own file]]

## Changes
- 2026-11-08 (per-track artwork Task 1): `SongEntity.toDomain()` derives `artworkUri =
  songArtworkUri(id, dateModified)` and ignores the `artwork_uri` column (read-time derivation, plan ruling R1: no
  Room migration, still v5). The group DAOs (albums, artists, folders, search) still select `artwork_uri` until Task 5
  removes those projections.
- 2026-11-08 (per-track artwork Task 5): `AlbumDao`, `ArtistDao`, `FolderDao`, `SearchDao` drop the `artwork_uri` projections and their
  representative-row `MIN(...)` picks; the Artist, Folder and artist-search queries are flattened (same columns, counts,
  grouping and order). Schema unchanged (v5; the column stays). The device DAO run (`connectedDebugAndroidTest`) is owed.
- 2026-11-09 (custom tags phase 1, Task 4): **v6** (`MIGRATION_5_6`): tables `custom_tags` (PK kind+id, unique
  `(kind, name_key)`), `custom_tag_counters` (per-kind highest ID ever issued; only rises, via `INSERT OR REPLACE …
  MAX(…)` because API 24's SQLite has no upsert), `song_custom_tags` (FK `song_id` → `songs.id` ON DELETE CASCADE; no
  FK to `custom_tags`, so unknown IDs are kept); `songs` gains `genre` and `file_tags_read`. `CustomTagDao` (interface
  with `@Transaction` defaults: `insertNew`, `applyFileTags`). `FakeCustomTagDao` in [[core-testing]]. The instrumented
  tests (10 DAO + the 5→6 migration) compile; their device run is owed (Motorola not connected). See [[Custom tags]].
- 2026-11-10 (final fix wave): `CustomTagDao.insertNew` refuses (`IllegalStateException`) instead of wrapping past
  `MAX_CUSTOM_TAG_ID`; new instrumented tests `insertNew_atCeiling_throwsAndInsertsNothing` and
  `applyFileTags_onDeletedSong_rollsBackAndKeepsCounter`.
- 2026-11-10: device run on the Motorola: `:core:database:connectedDebugAndroidTest` 117/117, every planned mutation
  caught; the v6 upgrade ran on the user's real database without trouble.
- 2026-11-10 (custom tags phase 2, Task 1): **v7** (`MIGRATION_6_7`): `songs.file_tags_generation` (bumped by the
  merge whenever a file changed or a re-read is forced). `CustomTagDao.applyFileTags` and `markFileTagsRead` take
  `expectedGeneration` and return `Boolean`: they write nothing when the row was reset since it was queried (or is
  gone), so a stale background read never overwrites a fresh save. Device: 121/121. The phase 1 test
  `applyFileTags_onDeletedSong_rollsBackAndKeepsCounter` is now `..._isSkippedAndKeepsCounter` (the check returns
  before any write). The `@Transaction` on `applyFileTags`/`markFileTagsRead` is load-bearing (the generation check and
  the writes must not interleave with the scanner's upsert); their KDoc says so.
- 2026-11-11 (custom tags phase 3, Task 1): `CustomTagDao` gains `deleteCustomTag` (entry and links; the counter
  stays), `replaceAll` (lists replaced, links kept, counters only rise), link-count queries (unknown IDs counted) and
  `insertNew` returning `null` at the ceiling (the last-ID race). No schema change (still v7). Device: 124/124.
- 2026-11-12 (custom tags phase 4, Task 1): `CustomTagDao.observeAllSongCustomTagLinks()` (every link, unknown IDs
  included). No schema change (v7). Device: 125/125.
- 2026-11-18 (tag sync phase B, Task 2): **v8** (`MIGRATION_7_8`, schema `8.json`): `tag_sync_state` (one row: revision,
  last synced time, last new-tag count) and `sync_file_updates` (one row per song: removed/added tag and subtag IDs as
  ascending comma lists, `created_at`; FK to `songs` with `ON DELETE CASCADE` — safe because `SongDao` upserts).
  `TagSyncDao.applySync` is the all-or-nothing compare-and-swap of a sync answer: it checks the lists still equal what
  was sent (kind, id, name), plans the per-song file updates **inside the transaction** from the links read there
  (`FileUpdateQueue` + `TagFileUpdatePlanner`), upserts rows (keeping `created_at`), deletes cancelled ones, replaces
  the lists, raises counters (never lowers; 0 ignored) and stores the state. A damaged pending row makes it throw and
  roll back (the queue is never read as fewer IDs). Device (Motorola): 145/145; removing `@Transaction` turns
  `applySync_isAllOrNothing` RED. Two device tests cannot fail on Android 16 (chunking under 32 766 variables; a
  selection the planner masks) and are recorded as such.
- 2026-11-26 (tag sync phase C, Tasks 2 and 4): no schema change (v8). `TagSyncDao.pendingRows()` returns the rows whose
  ID lists decode and deletes a damaged row in the same transaction (one rule-only warning); `applySync` drops a damaged
  row the same way instead of throwing (phase B's roll-back-forever gap closed) and returns `Int?` (null = the lists
  changed, else the rows it inserted or changed; `FileUpdateQueue` no longer re-upserts unchanged rows).
  **`completeFileUpdate(expected, fileIds)`** is a compare-and-swap on every column (song, lists, `created_at`) in one
  `@Transaction`: it deletes the row only if unchanged, and then stores `fileIds` as the file pass would (links,
  counters) and bumps `file_tags_generation`, so a file-pass read of the old file is dropped; `fileIds = null` (a format
  that can't take the field) leaves the links. Device (Motorola, 2026-11-26): 153/153; comparing only `song_id` turns
  `completeFileUpdate_rowChangedMeanwhile_*` and `completeFileUpdate_requeuedLater_*` RED.
- 2026-11-26 (tag sync phase D, Task 1): **v9** (`MIGRATION_8_9`, schema `9.json`): `ALTER TABLE tag_sync_state ADD
  COLUMN lists_hash TEXT` (`TagSyncStateEntity.listsHash: String? = null`). Additive; a migrated row has no hash and
  reads as "sync needed". Device (Motorola, 2026-11-26): 154/154, `MigrationTest.migrate8To9_keepsTheStateRowWithNoHash` included.
