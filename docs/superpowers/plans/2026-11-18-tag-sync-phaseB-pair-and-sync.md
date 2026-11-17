# Tag sync phase B: pair and sync by hand Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The owner can pair the phone with the PC from Manage tags, tap "Sync with PC", and get the merged tag lists
applied silently, with a "Last synced" line and the PC's file changes queued safely for phase C.

**Architecture:** Room v8 adds the sync state and a per-song file-update queue. A `TagSyncRepository` in `:core:data`
applies a sync answer in **one transaction, only if the lists are still what was sent** (compare-and-swap), together
with the new revision, the counters and the queued file updates. A `TagSyncEngine` in `:core:sync` runs one sync at a
time over phase A's client (rediscovering the PC by its pinned fingerprint when its address changed). The pairing
screen and the Manage tags menu and status line live in `:feature:tageditor`'s `managetags` package.

**Tech Stack:** Kotlin 2.2, Room (v8), Hilt, coroutines/Flow, Compose + the `:core:designsystem` kit, JUnit 4,
Robolectric, instrumented Room tests on the Motorola.

**Spec:** hub design `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 3 (anti-goals), § 5.2 (pairing),
§ 5.4 (merge, client side), § 6.2, § 6.3 (queue only; Apply is phase C); wire format YPS `Tag Sync API.md`; roadmap
[[2026-11-17-tag-sync-roadmap]] (R4–R7, R10, R12–R14; decisions 6–9); phase A as landed ([[core-sync]]).

## Global Constraints

- Copy (verbatim where the spec gives it): ⋮ items **"Pair with PC"**, **"Sync with PC"**, **"Unpair"**; status line
  **"Last synced 14:32 · 2 new tags"** (time `HH:mm`, local; the count part only when > 0: "1 new tag" / "N new
  tags"), **"PC not reachable"**, **"Not paired with a PC"**. British spelling; "Tracks" on screen, `Song` in code.
- Sync never blocks a screen: no loading overlay; the ⋮ item shows a small progress indicator while a sync runs.
- **Anti-goals (spec § 3):** a tag created on the phone never disappears because a sync replaced the list; a tag the
  user removed never comes back; no file is written in this phase.
- A sync answer is applied only inside one Room transaction that (a) checks the phone's lists still equal what was
  sent, (b) replaces the lists, (c) raises counters to `counters`, (d) stores revision and "last synced" lists,
  (e) upserts the file-update rows. All or nothing.
- File updates are per-song diffs (roadmap decision 8): `before` = the song's Room links with its pending diff
  applied; `after` = ops applied in order (`remap` replaces `from` with `to` when present, `strip` removes `from`);
  stored `removed = before − after`, `added = after − before`; a later batch composes onto the pending row. Rows for
  every affected song, whatever its format (Room has no format column; phase C reports unwritable formats).
- One sync at a time (single flight). Discovery retries at least 1 s apart. Never log a host, fingerprint, token or
  code; never write them outside the pairing file.
- Device name sent at pairing: `Build.MODEL`, trimmed, cut to 64 characters, control characters removed;
  `"Android phone"` if that leaves it empty.
- Phase A constraints still hold (`core/sync/.superpowers` constraints: private addresses only, pinning, redaction).
- Rules: [[Commits are user-triggered]], [[Device safety]] (`-s ZY22MBNVB4`; the user's installed app is touched only by
  `installBenchmark` in Task 7 with the user's go-ahead), [[Build UI from tokens and the kit]], [[No decorative toggles]],
  [[Subagents run on Opus]].

## Review Focus

1. **A tag created on the phone while a sync is in flight:** the answer is discarded (lists changed), the sync reruns
   from the old base, and the new tag is in the final list. Tests: Task 2 `applySync_listsChanged_writesNothing`, Task
   4 `localChangeDuringSync_retriesAndKeepsTheNewTag`.
2. **The app dies after YPS merged but before the phone applied** (or the answer is lost): the next sync runs from the
   old base and the file updates are not doubled. Tests: Task 2 `applySync_isAllOrNothing`, Task 1
   `plan_sameBatchTwiceOnUnchangedLinks_isIdempotentOnlyThroughTheTransaction` (documents why atomicity is needed).
3. **The PC's address changed (DHCP):** the engine rediscovers, accepts only a reply whose fingerprint equals the
   pinned one, saves the new host and retries once; a reply with another fingerprint is ignored. Test: Task 4
   `unreachable_rediscoversByPinnedFingerprint`.
4. **Two batches before the user applies the first** (chain `14→15`, then `3→14`): the pending diff composes so each
   file ends with the right IDs. Test: Task 1 `plan_chainAcrossBatches_composes`.
5. **"Sync with PC" tapped twice, or Unpair during a sync:** one sync runs; Unpair waits for it and then clears the
   pairing and the sync state (pending file updates are kept: they describe the phone's files). Tests: Task 4
   `syncTwice_runsOnce`, `unpairDuringSync_clearsAfterIt`.

---

### Task 1: Model types and the file-update planner (`:core:model`)

**Files:**
- Create: `core/model/src/main/kotlin/com/rolla/musicplayer/core/model/TagSync.kt`
- Modify: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/api/SyncWire.kt` (use the moved types),
  callers and tests in `:core:sync`
- Test: `core/model/src/test/kotlin/com/rolla/musicplayer/core/model/TagFileUpdatePlannerTest.kt`

**Interfaces:**
- Produces (moved from `:core:sync` api, same names and fields): `enum class FileOpKind { REMAP, STRIP }`,
  `data class FileOp(val kind: CustomTagKind, val op: FileOpKind, val from: Long, val to: Long?)`.
- Produces:
  ```kotlin
  data class SongTagDiff(val songId: String, val removed: CustomTagIds, val added: CustomTagIds)
  data class TagSyncState(val revision: Long, val lastSyncedAt: Long?, val lastNewCount: Int)
  object TagFileUpdatePlanner {
      /** Per-song diffs after [ops] (in order), composed onto [pending]; songs whose result equals their links are dropped. */
      fun plan(ops: List<FileOp>, links: Map<String, CustomTagIds>, pending: Map<String, SongTagDiff>): Map<String, SongTagDiff>
  }
  ```
- [ ] **Step 1: Failing tests:** remap present → removed {from}, added {to}; remap absent → no row; strip; ops of
  the other kind untouched; `plan_chainAcrossBatches_composes` (links {14}; batch 1 `14→15` → removed {14} added {15};
  batch 2 `3→14` on top → unchanged row, because the song's effective IDs {15} hold no 3); a pending diff whose result
  equals the links → dropped; `plan_sameBatchTwiceOnUnchangedLinks_isIdempotentOnlyThroughTheTransaction` (applying a
  remap chain twice composes differently: assert the second result, and say in the test's comment that Task 2's
  transaction is what keeps a batch from being planned twice).
- [ ] **Step 2:** RED. **Step 3:** implement (pure Kotlin). **Step 4:** GREEN; move `FileOp`/`FileOpKind` and keep
  every `:core:sync` test green. **Step 5:** stage nothing; report.

### Task 2: Room v8 — sync state, file-update queue, the compare-and-swap transaction (`:core:database`)

**Files:**
- Create: `entity/TagSyncStateEntity.kt` (table `tag_sync_state`: `id` INTEGER PK = 1, `revision` INTEGER NOT NULL,
  `last_synced_at` INTEGER NULL, `last_new_count` INTEGER NOT NULL DEFAULT 0), `entity/SyncFileUpdateEntity.kt`
  (table `sync_file_updates`: `song_id` TEXT PK REFERENCES `songs(id)` ON DELETE CASCADE, `removed_tag_ids`,
  `added_tag_ids`, `removed_sub_tag_ids`, `added_sub_tag_ids` TEXT NOT NULL (comma lists, ascending), `created_at`
  INTEGER NOT NULL), `dao/TagSyncDao.kt`, `migration/Migration7To8.kt`
- Modify: `MusicDatabase.kt` (version 8, entities, `tagSyncDao()`), `migration/Migrations.kt`, the Hilt DAO provider,
  `core/database/schemas/…/8.json` (exported)
- Test (instrumented, Motorola): `core/database/src/androidTest/…/TagSyncDaoTest.kt`, migration test 7→8 next to the
  existing ones

**Interfaces:**
- Produces:
  ```kotlin
  @Dao interface TagSyncDao {
      suspend fun state(): TagSyncStateEntity?            // null = never synced
      fun observeState(): Flow<TagSyncStateEntity?>
      suspend fun pendingUpdates(): List<SyncFileUpdateEntity>
      fun observePendingCount(): Flow<Int>
      suspend fun linksOf(songIds: List<String>): List<SongCustomTagCrossRef>
      suspend fun songIdsCarryingAny(kind: CustomTagKind, ids: List<Long>): List<String>
      @Transaction suspend fun applySync(
          expectedTags: List<CustomTagEntity>, expectedSubTags: List<CustomTagEntity>,
          newTags: List<CustomTagEntity>, newSubTags: List<CustomTagEntity>,
          counterTag: Long, counterSubTag: Long, state: TagSyncStateEntity, updates: List<SyncFileUpdateEntity>,
      ): Boolean                                            // false = lists changed since export, nothing written
      @Query("DELETE FROM tag_sync_state") suspend fun clearState()
  }
  ```
  `applySync` compares the current `custom_tags` rows (kind, id, name) with the expected ones exactly, then
  `replaceAll`-equivalent writes, raises counters (`raiseCounter`, never lowers; 0 ignored), upserts the state and the
  update rows. The cascade is safe: `SongDao` writes songs with `@Upsert` (an update, never delete-and-insert), and
  `song_custom_tags` already uses the same `ON DELETE CASCADE`, so a row goes only when its song leaves the library.
- [ ] **Step 1: Failing device tests:** `applySync_listsChanged_writesNothing` (insert a tag after "export" → false;
  lists, state and queue unchanged); `applySync_writesListsCountersStateAndUpdates`; `applySync_isAllOrNothing` (an
  update row for a song that does not exist violates the FK → exception; lists and state unchanged);
  `deletingASong_dropsItsUpdate`; `counters_neverLowered`; migration 7→8 keeps every v7 row and creates both tables.
- [ ] **Step 2:** RED on the Motorola: `ANDROID_SERIAL=ZY22MBNVB4 ./gradlew :core:database:connectedDebugAndroidTest`
  (quote the failing lines). **Step 3:** implement. **Step 4:** GREEN with the full Room suite (quote the count).

### Task 3: `TagSyncRepository` (`:core:data`)

**Files:**
- Create: `core/data/src/main/kotlin/com/rolla/musicplayer/core/data/repository/TagSyncRepository.kt` (+ `Impl`),
  binding in the existing repository module
- Modify: `CustomTagRepositoryImpl.kt` (make `importedEntities` / `checkName` `internal` so both use one validation)
- Test: `core/data/src/test/…/TagSyncRepositoryImplTest.kt` (fake `TagSyncDao`, as the module's other tests fake DAOs)

**Interfaces:**
- Consumes: Task 1 types, Task 2 DAO.
- Produces:
  ```kotlin
  interface TagSyncRepository {
      fun observeState(): Flow<TagSyncState?>
      fun observePendingFileUpdateCount(): Flow<Int>
      suspend fun state(): TagSyncState?
      /** Validates [merged] like an import; plans file updates; applies all in one transaction iff the lists still equal [sent]. */
      suspend fun applySyncResult(sent: CustomTagListFile, merged: CustomTagListFile, counters: CustomTagIds,
                                  revision: Long, ops: List<FileOp>, now: Long): ApplySyncResult
      suspend fun clearSyncState()   // keeps pending file updates
  }
  sealed interface ApplySyncResult { data class Applied(val newCount: Int) : ApplySyncResult
      data object ListsChanged : ApplySyncResult; data object InvalidLists : ApplySyncResult }
  ```
  `newCount` = entries in `merged` (both kinds) whose ID is not in `sent`. `counters` carries one ID per kind
  (`CustomTagIds(setOf(tag), setOf(subTag))`).
- [ ] Tests: invalid merged list (duplicate name ignoring case, ID 0, a 41-code-point name) → `InvalidLists`, DAO not
  called; affected songs = those carrying any `from` (per kind); pending rows composed; `ListsChanged` passed through;
  `newCount`. RED → implement → GREEN.

### Task 4: `TagSyncEngine` and pairing (`:core:sync`)

**Files:**
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/TagSyncEngine.kt`, `SyncOutcome.kt`,
  `DeviceName.kt`
- Modify: `core/sync/build.gradle.kts` (`implementation(project(":core:data"))`), `di/SyncModule.kt`
- Modify: `api/YpsSyncApi.kt`: extract `interface TagSyncApi` with its three calls (`YpsSyncApi` implements it, Hilt
  binds it) so the engine is tested against a fake; `net/YpsDiscovery.kt` gets `interface PcDiscovery` the same way
- Test: `core/sync/src/test/…/TagSyncEngineTest.kt`, `DeviceNameTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  sealed interface SyncOutcome {
      data class Synced(val newCount: Int, val at: Long) : SyncOutcome
      data object NotPaired : SyncOutcome; data object PcNotReachable : SyncOutcome
      data object PairingInvalid : SyncOutcome      // 401, 403 clientId mismatch, PinMismatch
      data object PcNotSetUp : SyncOutcome          // 409
      data object PcBusy : SyncOutcome              // 429, 5xx, ListsChanged three times
      data object Rejected : SyncOutcome            // 400/413/415, InvalidLists, Malformed
  }
  sealed interface PairOutcome { data object Paired : PairOutcome; data object WrongCode : PairOutcome
      data object CodeExpired : PairOutcome; data object TooManyAttempts : PairOutcome
      data object PcNotSetUp : PairOutcome; data object PcNotReachable : PairOutcome; data object Failed : PairOutcome }
  @Singleton class TagSyncEngine @Inject constructor(api: TagSyncApi, discovery: PcDiscovery, store: SyncPairingStore,
      tags: CustomTagRepository, sync: TagSyncRepository, clock: () -> Long /* @Provides System::currentTimeMillis */) {
      val isSyncing: StateFlow<Boolean>
      fun observePaired(): Flow<Boolean>
      suspend fun syncNow(): SyncOutcome
      suspend fun pair(pc: DiscoveredPc, code: String): PairOutcome   // then runs the first sync (base 0)
      suspend fun unpair()
  }
  fun deviceName(model: String?): String
  ```
- Algorithm (`syncNow`, under a `Mutex`; a second caller waits and returns the same outcome kind of the run it joined
  is acceptable: simplest is `mutex.withLock`, and `isSyncing` true while held): load pairing → `NotPaired`; base =
  `state()?.revision ?: 0`; `sent = tags.exportLists()`; `api.sync`; on `Ok` → `applySyncResult` → `Applied` →
  `Synced`; `ListsChanged` → repeat from export with the **same** base, at most 3 attempts → `PcBusy`; `Unreachable`
  → `discovery.discover()` (broadcast), keep replies whose fingerprint equals the pinned one; if one: save the pairing
  with the new host and retry once; else `PcNotReachable`. Map the rest as in `SyncOutcome`.
- `pair`: `completePairing(SyncEndpoint(pc.host, pc.port, pc.fingerprint), code, deviceName(Build.MODEL))`; `Ok` →
  `store.save`, `sync.clearSyncState()`, then `syncNow()` (its outcome does not change `Paired`). Map 403 →
  `WrongCode`, 410 → `CodeExpired`, 429 → `TooManyAttempts`, 409 → `PcNotSetUp`, `Unreachable`/`PinMismatch` →
  `PcNotReachable`/`Failed`.
- `unpair`: `mutex.withLock { store.clear(); sync.clearSyncState() }`.
- [ ] Tests (fakes for api, discovery, store, repositories; a test clock): every mapping above; Review Focus 1, 3, 5
  (`localChangeDuringSync_retriesAndKeepsTheNewTag`, `unreachable_rediscoversByPinnedFingerprint` incl. a reply with
  another fingerprint ignored, `syncTwice_runsOnce`, `unpairDuringSync_clearsAfterIt`); `deviceName` cases (blank,
  70 chars, a control character). RED → implement → GREEN; three mutations run and caught.

### Task 5: Pairing screen (`:feature:tageditor`, `managetags/pairing`)

**Files:**
- Create: `PairWithPcScreen.kt`, `PairWithPcViewModel.kt`, `PairWithPcUiState.kt` (+ tests: ViewModel JVM test,
  Compose UI test with Robolectric as the module's other screens do)
- Modify: `feature/tageditor/build.gradle.kts` (`implementation(project(":core:sync"))`)

**Behaviour (copy is Claude's call where the spec gives none; keep it short, British):**
- On open: discovery runs (spinner row "Looking for your PC…"); each found PC is a row: its address and the short
  fingerprint (first 4 groups of 4 hex characters). "Search again" (disabled for 1 s after a search). "Enter address"
  opens a field (IPv4 or name); "Find" runs `discover(target = that address)` and shows the reply as a row, or "No PC
  answered at that address".
- Choosing a row opens the confirm step: the **full** fingerprint in 16 groups of 4 (monospace from the kit's type
  scale) with "Compare it with the fingerprint shown on the PC (`--pairing-code`)", a 6-digit code field (number
  keyboard), "Pair" enabled only for 6 digits.
- Pair → `engine.pair`; outcomes: Paired → back to Manage tags with "Paired with your PC"; WrongCode "Wrong code";
  CodeExpired "The code has expired. Get a new one on the PC"; TooManyAttempts "Too many attempts. Try again later";
  PcNotSetUp "The PC's tag list is not set up yet"; PcNotReachable "PC not reachable"; Failed "Pairing failed".
- Nothing here blocks the rest of the app; leaving the screen cancels discovery.
- [ ] Tests: ViewModel state for each step and outcome (fake engine/discovery); UI test for the confirm step (full
  fingerprint shown in groups; Pair disabled until 6 digits). RED → implement → GREEN.

### Task 6: Manage tags menu, status line and navigation

**Files:**
- Modify: `managetags/ManageCustomTagsViewModel.kt`, `ManageCustomTagsUiState.kt`, `ManageCustomTagsScreen.kt` (+
  tests); `app/src/main/kotlin/com/rolla/musicplayer/navigation/Routes.kt` (`data object PairWithPc : Route`),
  `MiniPlayerVisibility.kt` (hidden like `ManageCustomTags`), `MainActivity.kt` (destination + callbacks)

**Behaviour:**
- ⋮ (existing Export, Import kept): when not paired, **"Pair with PC"**; when paired, **"Sync with PC"** (progress
  indicator while `isSyncing`) and **"Unpair"** (confirm dialog "Unpair from the PC? Tags stay on this phone."), plus
  "Pair with PC" to pair again.
- Status line under the top bar (kit typography, secondary colour): not paired → "Not paired with a PC"; after a sync
  → "Last synced HH:mm · N new tags" (count part only when > 0); last outcome PcNotReachable → "PC not reachable";
  PairingInvalid → "Pair with the PC again"; PcNotSetUp → "The PC's tag list is not set up yet"; PcBusy/Rejected →
  "Sync failed. Try again later". The line comes from `TagSyncRepository.observeState()` plus the engine's last
  outcome (held in the engine as a `StateFlow<SyncOutcome?>`; add it to Task 4's surface if Task 4 is done, as a
  small amendment).
- [ ] Tests: ViewModel maps pairing state + outcomes to the line and menu; a sync while an editor is open is the
  phase 3 "import from inside an editor" case: add one ViewModel test in the single editor proving a silent list
  replacement that drops a ticked unknown ID keeps it in the file at save (reuse the phase 3 test pattern).

### Task 7: Device walk with YPS (the owner) and the vault

- [ ] **Read-only first:** `adb -s ZY22MBNVB4 devices`; the PC's network is Private; YPS log shows
  `SYNC — listening on 47321`.
- [ ] Install over the user's app only after asking: `ANDROID_SERIAL=ZY22MBNVB4 ./gradlew :app:installBenchmark`
  (Room 7 → 8 migration runs on the real library; check logcat for a crash).
- [ ] **The owner** runs `--pairing-code` on the PC; on the phone: Manage tags ⋮ → Pair with PC → the PC appears →
  fingerprint groups match the PC's → code → Paired; status "Last synced HH:mm · N new tags"; tags from the PC
  (e.g. "DNB", "set") appear in Manage tags with their YPS IDs; tracks downloaded by YPS now show their chips.
- [ ] YPS walk steps 5–7 (YPS plan Task 8): the PC's registry lists the phone as a client with a token hash only
  (elevated `type` of `%ProgramData%\YouTubePlaylistService\tags\registry.json` by the owner, or the YPS log line);
  a second "Sync with PC" with no changes reports no new tags.
- [ ] **Wrong fingerprint (phase A n3):** an instrumented test `PinMismatchOnDeviceTest` (androidTest of `:core:sync`,
  arguments `ypsHost`, `ypsFingerprint`) calls `revision` with the fingerprint's last hex digit flipped → `PinMismatch`;
  delete `core/sync/build/outputs/androidTest-results/connected/` afterwards.
- [ ] Unpair → "Not paired with a PC"; tags stay.
- [ ] Vault: [[core-sync]] (engine, outcomes), [[core-database]] (v8 tables, migration), [[core-data]]
  (`TagSyncRepository`), [[feature-tageditor]] (pairing screen, menu, status line), [[Custom tags]] Progress, the
  phase B rulings ledger, [[Backlog]] (phase C next), `CLAUDE.md` (Room v8, status). Report hub impact (the hub note
  `docs/03 Systems/RollaMusicPlayer.md`: pairing works; Room v8).

## Phase gate B → C
- `sync_file_updates` rows are exactly what phase C's Apply needs (song ID + per-kind removed/added sets); the
  pending count Flow exists for the banner.
- Every screen holding tag state across a navigation to Manage tags (single and batch editors, Find tracks) still
  meets its phase 3/4 guarantees after a silent apply (Task 6's editor test plus the walk).
