---
type: module
status: active
gradle: ":core:data"
code: "core/data"
owners: ["[[data-layer-agent]]", "[[media-scanning-agent]]"]
tags: [module]
related: ["[[Modules]]", "[[Home and library]]", "[[Per-track artwork]]", "[[Album artwork disk cache]]", "[[Artwork comes from the track's own file]]"]
---

# core-data

`:core:data` — Repositories and the MediaStore scanner (`MediaScanner`, `LibraryIndexer`: incremental sync, mutex-serialised manual rescan, targeted `syncSongs`), the artwork disk cache (per-album today, per-track after [[Per-track artwork]]).

- **Owner agent(s):** [[data-layer-agent]], [[media-scanning-agent]]
- **Features:** [[Home and library]], [[Per-track artwork]]
- **Decisions and rules:** [[Album artwork disk cache]], [[Artwork comes from the track's own file]]

## Changes
- 2026-11-08 (per-track artwork Task 1): `MediaScanner.readSongs` writes the per-track value
  (`songArtworkUri(id, dateModified)`) into the `artwork_uri` column; `MediaStoreColumns.ALBUM_ART_URI` is deleted.
- 2026-11-08 (per-track artwork Task 2): `artwork/SongArtworkCache` + `SongArtworkCacheImpl` (files
  `{songId}-{version}.jpg`, zero-byte `.none` markers for "no picture", 32 MiB budget, temp-file + rename publish),
  `EmbeddedArtworkDecoder` / `RetrieverArtworkDecoder` (`MediaMetadataRetriever.getEmbeddedPicture()`, 512 px, JPEG
  85; `calculateInSampleSize` moved here from `BitmapArtworkDecoder`). `DataModule` binds it with
  `@SongArtworkCacheDir` = `cacheDir/song_art`, alongside the album cache until Task 6.
- 2026-11-08: `SettingsRepository` KDoc points at `docs/08 Project/History/v1-phases/PHASE6-SETTINGS.md` (vault move).
- 2026-11-08 (per-track artwork Task 6): the per-album cache is deleted (`AlbumArtworkCache`, its impl and dir
  qualifier, `ArtworkDecoder`, `BitmapArtworkDecoder`, their test and `DataModule` bindings). `SongArtworkCache` is the
  only artwork cache; no Kotlin code reads MediaStore's `audio/albumart` any more.
- 2026-11-10 (custom tags phase 1, Task 5): the scan reads `ROLLA_TAGS` and the genre from files. `FileTagPass`
  (batches of 50, newest `date_modified` first) runs on its own long-lived scope (`@FileTagPassScope`); `LibraryIndexer`
  calls the non-suspending `request()` after its upsert and returns at once (requests during a run coalesce into one
  more run; any Throwable per row marks the row read and is counted, never crashes; SDD rulings 7–8).
  `SongFileSource`/`AndroidSongFileSource` reads in place when the `DATA` path is readable, else copies to
  `cacheDir/file_tag_reads/` (always on API 29) and deletes the copy. `ScannedSong.toEntity` keeps `genre` and
  `file_tags_read` only for an unchanged file; `syncSongs` forces a re-read. MediaStore `GENRE` on API 30+ only. Log tag
  `FileTagPass`: `read N files (F failed) in T ms`. Depends on [[core-tagio]].
- 2026-11-10 (custom tags phase 1, Task 6): `CustomTagRepository` (observe lists in library order, create, rename,
  per-song IDs incl. unknown ones; names trimmed, 1–40 code points, unique per list ignoring case).
- 2026-11-10 (custom tags phase 2, Task 1): `ScannedSong.toEntity` bumps `fileTagsGeneration` on a changed file or a
  forced re-read; `FileTagPass` applies with the queried generation, and a skipped apply leaves the row unread for its
  own loop to read again (a row deleted mid-read counts as skipped).
- 2026-11-10 (final fix wave): `CustomTagNameResult.LimitReached` when the list's next ID would pass
  `MAX_CUSTOM_TAG_ID`; lists tie-break by name then ID, as playlists do; `rename` validates the name before the ID
  lookup (KDoc, Ruling 9).
- 2026-11-11 (custom tags phase 3, Task 1): `CustomTagRepository` gains `delete`, `songIdsCarrying`,
  `observeLinkCounts`, `exportLists`, `previewImport` (`ImportClash(kind, id, oldName, newName, songCount)`),
  `applyImport` (validates names and uniqueness with the repository's own rules) and `reserveIds`; `create` maps a full
  list to `LimitReached` (the DAO returns null instead of throwing).
- 2026-11-12 (custom tags phase 4, Task 1): `CustomTagRepository.observeSongCustomTags()` (song ID → known
  `SongCustomTags`, library order; `@Suppress("TooManyFunctions")`), and `SongFinder.observeMatches(Flow<SongFilter>)`
  (in-memory AND filter over the library and the links, library order, live on link changes; bound in `DataModule`).
- 2026-11-18 (tag sync phase B, Task 3): `TagSyncRepository` (+ `Impl`, bound in `DataModule`): `applySyncResult(sent,
  merged, counters, revision, ops, now)` validates **only the merged lists** and the counters (0..`MAX_CUSTOM_TAG_ID`,
  one ID per kind) with the import's rules (`importedEntities`/`checkName`, now `internal`), computes `newCount`
  (merged IDs not in `sent`) and applies through `TagSyncDao.applySync` → `Applied(newCount)` / `ListsChanged` /
  `InvalidLists` (one warning naming only the rule and the kind, never a tag name). `observeState`,
  `observePendingFileUpdateCount`, `clearSyncState` (pending file updates kept). The phone's own `sent` list is not
  checked against the naming rules (the DAO's compare-and-swap already checks it, and a later rule change must not fail
  every sync), but the merged lists must still hold every ID the phone sent, per kind, unless a strip or remap of that
  kind in the same answer accounts for it; otherwise `InvalidLists` (a sync never removes a phone tag silently).
- 2026-11-26 (tag sync phase C, Task 2): `TagSyncRepository.pendingFileUpdates()` (each a `PendingFileUpdate(diff,
  token)`; the token is the row as read, never logged), `isFileUpdatePending(update)` and `completeFileUpdate(update,
  fileIds)` (the DAO's compare-and-swap); `applySyncResult` returns `Applied(newCount, queuedSongs)`.
- 2026-11-26 (tag sync phase D, Task 1): `applySyncResult` stores `listsHash` (SHA-256 lowercase hex over the stored
  rows sorted by kind name then id, each `"KIND\tid\tname\n"`) with the sync state; **`hasUnsyncedListChanges()`** is
  true when there is no state, no hash, or the current lists hash differently (a rename, create or delete since the
  last applied sync; a change undone again reads as no change). `TagSyncTriggers` also reads it when a
  list-change debounce fires (walk fix W1), so a sync's own apply requests no check. Device-walked on the Motorola (2026-11-27).
