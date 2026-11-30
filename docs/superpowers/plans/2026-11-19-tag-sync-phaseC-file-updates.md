# Tag sync phase C: file updates and the known gaps Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The PC's queued tag changes reach the phone's files through an "Update N tracks · Apply" banner with Android's
write consent (and a notification when allowed), and every known gap from phases A–B is closed.

**Architecture:** The delete loop in `ManageCustomTagsViewModel` becomes a reusable per-song rewrite run
(`SongTagRewriter`) that takes a transform of the file's IDs; Manage tags' delete and the new Apply both use it. Apply
reads each file fresh and writes `(inFile − removed) ∪ (added ∩ current list)`, which is idempotent, so a crash between
a write and its queue row's removal is harmless. Queue rows are removed with a compare-and-swap (only if unchanged), so
a newer batch queued meanwhile survives. The engine reports how many songs a sync queued; a notifier posts one
notification only when notifications are already allowed.

**Tech Stack:** Kotlin 2.2, Room v8 (no schema change planned), Hilt, Compose + kit, `MediaWriteRequester`,
`NotificationManagerCompat`, JUnit 4, Robolectric, the Motorola.

**Spec:** hub design `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 3 (anti-goals), § 6.3; roadmap
[[2026-11-17-tag-sync-roadmap]] (R8, R9, R14; phase gate B → C); the gaps in [[Known Issues]], [[Backlog]] and
[[2026-11-18-tag-sync-phaseB-pair-and-sync rulings]].

## Global Constraints

- Copy (spec § 6.3, verbatim): banner **"Update 14 tracks for synced tag changes · Apply"** ("1 track" / "N tracks");
  result **"Updated X of N tracks."** (the existing delete message); when some formats can't be written, add
  **" M can't be updated (format)."**; declined consent: **"Tracks not updated. They stay pending."** British spelling,
  "Tracks" on screen.
- **No file is written without the user's consent** (one batched system prompt on Android 11+; the legacy permission at
  ≤ 28; the API 29 recovery prompt per file, as today). Declining keeps every row pending.
- **Apply writes `(inFile − removed) ∪ (added ∩ currentList)` per kind**, `inFile` read from a fresh copy of the file at
  write time: never re-add an ID that is not in the current list (a tag deleted on the phone stays deleted), never touch
  IDs the diff doesn't name (a tag the user changed meanwhile is kept), never touch a frame other than `ROLLA_TAGS`.
- A queue row is removed only after its file was written or found already correct, and only if the row is unchanged
  since Apply read it (compare-and-swap); a row whose song's format can't be written (M4A, WAV, OGG) is removed and
  counted as "can't be updated".
- The notification is posted only when notifications are already allowed (`NotificationManagerCompat
  .areNotificationsEnabled()` and, on 33+, `POST_NOTIFICATIONS` granted); the app never asks for the permission.
  Tapping it opens Manage tags.
- Phase A/B constraints still hold (private peers, pinning, redaction, single flight, no logging of hosts, codes, tokens
  or tag names).
- Rules: [[Commits are user-triggered]], [[Device safety]] (tag writes on the phone are done by the user's hand; the
  controller never taps Apply), [[Build UI from tokens and the kit]], [[Subagents run on Opus]].

## Review Focus

1. **A tag deleted on the phone after its update was queued** (queued `+15`, then "Delete 15"): Apply does not write 15
   back. Test: Task 3 `apply_neverAddsAnIdMissingFromTheList`, Task 4 `deleteThenApply_keepsTheTagDeleted`.
2. **The app dies after writing a file but before removing its row:** the next Apply writes the same IDs again (no
   change) and removes the row. Test: Task 3 `apply_isIdempotent`.
3. **A sync queues a newer diff for a song while Apply runs:** the newer row survives Apply. Test: Task 2
   `completeFileUpdate_rowChangedMeanwhile_keepsIt`.
4. **An Import confirmed while a sync runs** (gap from phase B): the import waits for the sync, then clears the sync
   state, so it can never be sent as deletions. Test: Task 5 `importDuringSync_runsAfterItAndClearsState`.
5. **A damaged queue row** (gap from phase B): it is dropped with a warning and counted, instead of blocking every sync.
   Test: Task 2 `applySync_damagedPendingRow_isDroppedNotThrown`.

---

### Task 1: `SongTagRewriter`, the shared per-song rewrite run (behaviour-preserving)

**Files:** create `feature/tageditor/.../managetags/SongTagRewriter.kt`; modify `ManageCustomTagsViewModel.kt` (delete
uses it); tests: keep every existing delete test green unchanged, add `SongTagRewriterTest`.

**Interfaces — Produces:**
```kotlin
sealed interface RewriteOutcome { data object Written : RewriteOutcome; data object Unchanged : RewriteOutcome
    data object CannotWriteFormat : RewriteOutcome; data object Failed : RewriteOutcome
    class NeedsRecovery(val exception: RecoverableSecurityException) : RewriteOutcome }
class SongTagRewriter @Inject constructor(songFileResolver, rollaTagsFileIo, @TagEditorIoDispatcher ioDispatcher) {
    /** One song: copy → read the file's IDs → transform → write and persist only if changed. Cleans the copy up. */
    suspend fun rewrite(song: Song, transform: (CustomTagIds) -> CustomTagIds, isApi29: Boolean): RewriteOutcome
    suspend fun retryAfterRecovery(song: Song): RewriteOutcome   // API 29: persist the already-edited copy
}
```
- [ ] Move the delete loop's per-file logic (`attempt`, `removeId`, `retryPersist`, copy cleanup) into the rewriter;
  the delete passes `{ it.minusId(tag.kind, tag.id) }`. Every existing `ManageCustomTagsViewModelTest` delete test passes
  unchanged (the refactor's proof); new tests: transform applied to the fresh read, unchanged → nothing persisted, M4A
  → `CannotWriteFormat` without writing, exception → `Failed` and the copy deleted, cancellation rethrown.

### Task 2: Queue maintenance and the damaged-row gap (`:core:database`, `:core:data`)

**Files:** `TagSyncDao.kt`, `FileUpdateQueue.kt`, `SyncFileUpdateEntity.kt`, `TagSyncRepository(Impl).kt` + tests (JVM
and device).

**Interfaces — Produces:**
```kotlin
// TagSyncDao
suspend fun pendingRows(): List<SyncFileUpdateEntity>
@Transaction suspend fun completeFileUpdate(expected: SyncFileUpdateEntity): Boolean   // delete only if unchanged
// TagSyncRepository
suspend fun pendingFileUpdates(): List<PendingFileUpdate>     // (row snapshot, SongTagDiff); damaged rows dropped
suspend fun completeFileUpdate(update: PendingFileUpdate): Boolean
data class PendingFileUpdate(val diff: SongTagDiff, internal val token: Any)   // token = the row snapshot
// ApplySyncResult.Applied gains `queuedSongs: Int` (rows inserted or changed by this answer)
```
- [ ] **Damaged rows (gap):** in `applySync` and in `pendingRows` decoding, a row whose lists don't decode is deleted in
  the same transaction with one warning (rule only, no IDs) instead of throwing. Device tests:
  `applySync_damagedPendingRow_isDroppedNotThrown`, `completeFileUpdate_rowChangedMeanwhile_keepsIt`,
  `completeFileUpdate_unchanged_deletes`; JVM: `queuedSongs` count. Mutation: compare only `song_id` in
  `completeFileUpdate` → RED.

### Task 3: The apply rule (`:core:model`, pure)

**Files:** `core/model/.../TagSync.kt` + test.

**Produces:** `fun SongTagDiff.applyTo(inFile: CustomTagIds, known: CustomTagIds): CustomTagIds` =
per kind `(inFile − removed) ∪ (added ∩ known)`.
- [ ] Tests: `apply_neverAddsAnIdMissingFromTheList`, `apply_keepsIdsTheDiffDoesNotName`, `apply_isIdempotent`
  (applying twice equals once), per-kind independence. Mutations: drop `∩ known`; replace instead of union → RED.

### Task 4: The banner and Apply (`:feature:tageditor`)

**Files:** `ManageCustomTagsViewModel.kt`, `ManageCustomTagsUiState.kt`, `ManageCustomTagsScreen.kt` + tests.

**Behaviour:**
- Banner above the lists while `observePendingFileUpdateCount() > 0`: "Update N tracks for synced tag changes ·
  Apply" (kit components; not dismissible; hidden while the delete runs).
- Apply: read `pendingFileUpdates()`; resolve songs (a song no longer in the library: complete its row, count nothing);
  one batched consent for the writable ones (`MediaWriteRequester`, as the delete does); then per song
  `SongTagRewriter.rewrite(song, { diff.applyTo(it, currentKnownIds) })` with `currentKnownIds` read from the lists at
  Apply time; `Written`/`Unchanged` → `completeFileUpdate`; `CannotWriteFormat` → `completeFileUpdate` and count;
  `Failed` → keep the row; `NeedsRecovery` → the existing API 29 prompt flow. Then `TagSaveFinalizer` re-indexes the
  written songs (as the delete does). Progress line reuses the delete's. Result messages per Global Constraints.
- Declined consent → "Tracks not updated. They stay pending." and nothing written.
- [ ] Tests: banner count and copy ("1 track"/"N tracks"); consent declined keeps rows; `deleteThenApply_keepsTheTagDeleted`
  (queue +15, delete 15 through the screen's delete, Apply → the fake file never gains 15); format rows counted and
  removed; failure keeps the row; a newer row queued during Apply survives (fake repository CAS). Mutations: complete
  the row on `Failed`; skip the consent → RED.

### Task 5: The other gaps (import race, silent clear, unpair copy)

- [ ] **Import during a sync:** add `suspend fun <T> TagSyncEngine.runExclusive(block: suspend () -> T): T` (waits for
  a running sync; holds the engine's mutex). Manage tags' import confirm runs `applyImport` + `clearSyncState` inside
  it when paired. Test `importDuringSync_runsAfterItAndClearsState` (the sync's retry never sends the imported lists
  with the old base). Mutation: run outside `runExclusive` → RED.
- [ ] **Silent clear failure:** if `clearSyncState` throws after a successful import, retry once; if it fails again
  show "Import done, but the next sync may remove tags on the PC. Unpair and pair again to be safe." and log the class
  name. Test both paths.
- [ ] **Unpair copy (re-pair limitation):** the Unpair confirm body becomes "Unpair from the PC? Tags stay on this
  phone. Tags you deleted here since the last sync may come back if you pair again." Test the text.

### Task 6: The notification

- [ ] **Step 0, read-only probe:** list the merged release manifest's permissions; record whether
  `POST_NOTIFICATIONS` is declared and whether the app ever requests it (grep). If it is not declared, the notifier
  still works on ≤ 32 and is a no-op on 33+ (the app never asks); do not add the permission (allowlist unchanged) and
  record that in the ledger.
- [ ] `SyncOutcome.Synced` gains `queuedSongs: Int` (from Task 2's `ApplySyncResult.Applied.queuedSongs`); update the
  engine and its tests.
- [ ] `TagSyncNotifier` (`:core:sync` or `:app`, wherever the existing notification channel code lives — check): after
  a `Synced` outcome whose `queuedSongs > 0`, post "Update N tracks for synced tag changes" on a "Tag sync" channel
  (low importance), only when allowed (Global Constraints); tap opens Manage tags (deep link or the main activity
  with an extra, following the app's existing pattern). Never when the sync was started from Manage tags while it is in
  the foreground (the banner already shows). Robolectric tests: allowed → posted once; not allowed → nothing; foreground
  Manage tags → nothing.

### Task 7: YPS KI-29 (YouTubePlaylistService repo, separate commit)

- [ ] `--pairing-code` prints the fingerprint in groups of 4 separated by spaces (16 groups); `fingerprint.txt` and the
  API stay ungrouped. xUnit test on the formatter; update YPS `CLI tag import-export.md` and close KI-29. The installed
  service needs a reinstall to show it (the owner's call).

### Task 8: Device walk (the owner) and the vault

- [ ] Install over the user's app only after asking (`installBenchmark`); no Room migration this phase.
- [ ] **A real strip end to end, with a throwaway tag (the owner's hands on the phone):** the owner pairs, creates the
  tag "zz-sync-test" in Manage tags and ticks it on one track (a tag write by the owner's hand), syncs; the controller,
  **after asking the owner** (it writes to the real registry), deletes "zz-sync-test" through YPS's loopback API as the
  local AFE client (`sync\local-client.token`, read without elevation; a PowerShell script; no token printed): sync 1
  with `baseRevision` 0 and the current master lists (establishes the AFE snapshot), sync 2 with that revision and the
  lists minus "zz-sync-test" (a client delete → YPS records a strip for the other clients); the owner syncs → the banner "Update 1
  track…" → Apply → consent → "Updated 1 of 1 tracks."; the track's chips no longer show the tag. Delete-then-apply on
  the phone with a second throwaway tag proves Review Focus 1 by hand if time allows.
- [ ] The notification: if allowed on the phone, a sync from outside Manage tags (e.g. after pairing) posts it; tap
  opens Manage tags. If not allowed, record that nothing was posted.
- [ ] Vault: [[core-sync]], [[core-database]], [[core-data]], [[feature-tageditor]], [[Custom tags]], [[Known Issues]]
  (close the gaps), [[Backlog]] (phase D next), the phase C rulings ledger; hub report.

## Phase gate C → D
- Apply is idempotent per row and never writes without consent (Task 3, Task 4 tests and the walk).
- `runExclusive` exists for phase D's automatic triggers to share.
