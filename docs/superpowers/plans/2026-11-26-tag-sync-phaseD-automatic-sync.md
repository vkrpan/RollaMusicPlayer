# Tag sync phase D: automatic sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tag changes made on the PC reach the phone, and the phone's own list changes reach the PC, without "Sync with
PC": at app start and resume, shortly after a local list change, and every 15 minutes in the background.

**Architecture:** Each automatic trigger runs one **check**, `TagSyncEngine.syncIfNeeded()`: no pairing → nothing; no
sync state or local list changes since the last applied sync → `syncNow()`; otherwise a cheap `GET /tags/revision`, and
`syncNow()` only when it does not answer "same revision". "Local list changes" is a SHA-256 of the lists stored with the
sync state (Room v9, one column) and compared with the lists now. `TagSyncTriggers` (app-long, `:core:sync`) turns app
start/resume and a debounced list change into checks, one at a time, on Wi-Fi only; WorkManager runs the same check
every 15 minutes on an unmetered network while paired. Failures reuse the existing status line ("PC not reachable").

**Tech Stack:** Kotlin 2.2, Room v9, Hilt (an `@EntryPoint` for the worker, no `hilt-work`), WorkManager
`work-runtime-ktx`, `ConnectivityManager`, coroutines (`debounce`, a conflated `Channel`), JUnit 4, Robolectric,
`work-testing`, the Motorola.

**Spec:** hub design `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 6.2; roadmap
[[2026-11-17-tag-sync-roadmap]] (R11; cross-phase decisions 1, 3, 7); phase gate C → D in
[[2026-11-19-tag-sync-phaseC-file-updates]]; the user's ruling of 2026-11-26 in
[[Network is allowed for LAN tag sync only]] (automatic syncs on Wi-Fi only). The user opted out of further design
questions ("You can proceed with development"), so the design calls below are Claude's, recorded here.

## Design calls (Claude's, for the user to check)

1. **A check skips the poll when it already knows a sync is needed** (no sync state, or local list changes): the sync
   carries the changes anyway. R11 reads "each check polls"; this saves one request and changes no outcome.
2. **Any poll answer other than "same revision" leads to `syncNow()`** (a moved revision, 401, unreachable, …): the
   sync run already rediscovers a moved PC and maps every failure to the status line. No second mapping.
3. **An "up to date" poll clears a failure the status line shows** (compare-and-set on the outcome it saw before the
   poll), so "PC not reachable" goes away when the PC answers again. The "Last synced" time stays the last real sync.
4. **Wi-Fi only** means: the foreground triggers check `NetworkCapabilities.TRANSPORT_WIFI` on the active network when
   the check runs; the worker's constraint is `NetworkType.UNMETERED` (the spec's "unmetered Wi-Fi"). Any Wi-Fi counts,
   not only home: the phone cannot tell home Wi-Fi apart without a location permission.
5. **Debounce 5 s** after the last list change: a burst of renames or deletes goes as one check.
6. **No `hilt-work`:** the worker reaches the engine through an `@EntryPoint`; WorkManager keeps its default
   initializer. One dependency (`work-runtime-ktx`) instead of three plus a custom `Configuration.Provider`.
7. **Automatic syncs are silent:** no snackbar or toast; failures show only in the status line, as the spec says. The
   existing notification (queued file updates, outside Manage tags) is unchanged.

## Global Constraints

- **Automatic syncs run on Wi-Fi only** (user, 2026-11-26). App start/resume and the list-change trigger run a check
  only if the active network has `TRANSPORT_WIFI` at that moment; off Wi-Fi nothing goes out (no poll, no discovery
  broadcast). "Sync with PC" by hand is unchanged and works on any network.
- **The check:** not paired → `null`, no network. No sync state, or `hasUnsyncedListChanges()` → `syncNow()`. Else
  `api.revision(...)`: `ApiResult.Ok` with `revision == state.revision` → `null` (nothing sent); anything else →
  `syncNow()`.
- **Periodic work:** unique periodic work named `tag-sync-check`, every **15 minutes**, policy `KEEP`, constraint
  `NetworkType.UNMETERED`; enqueued while paired, cancelled when unpaired. The worker returns `Result.success()` whatever
  the outcome (the next period is the retry).
- **Copy:** no new strings. Failures show through the existing `syncStatusLine` ("PC not reachable", …).
- **Locks:** a trigger never runs inside `TagSyncEngine.runExclusive` (not reentrant); checks call only `syncIfNeeded`.
  Apply's per-song writes and the paired import keep their lock (a sync waits for them, as today).
- **Room v9:** one additive nullable column `tag_sync_state.lists_hash TEXT`; every v8 row and table kept.
- **Permissions:** the release allowlist gains exactly what the merged release manifest gains. Expected:
  `android.permission.ACCESS_NETWORK_STATE` only (WorkManager merges it and the Wi-Fi check needs it; `WAKE_LOCK`,
  `FOREGROUND_SERVICE` and `RECEIVE_BOOT_COMPLETED` are already allowed). Any other new permission stops Task 4 for a
  controller ruling.
- Phase A–C constraints hold: private peers, pinning, redaction (no host, fingerprint, token, code or tag name logged),
  single flight, network code only in `:core:sync`, no network library on the release classpath.
- Rules: [[Commits are user-triggered]] (no commits; the user commits phases C and D together, staged by name, without
  `docs/design/calibration/`; each task ends with a tree snapshot in the ledger), [[Device safety]] (the Motorola only;
  ask before installing over the user's app and before any write to the real YPS registry; tag changes on the phone are
  the owner's hands), [[Subagents run on Opus]], edit files with Write/Edit.

## Review Focus

1. **A sync ends while a poll is in flight** (a manual "Sync with PC" fails while the automatic poll is waiting): the
   poll's "up to date" must not clear that newer outcome. Test: Task 2 `syncIfNeeded_upToDate_keepsANewerOutcome`.
2. **A list change made off Wi-Fi** is pushed at the first check back on Wi-Fi (the hash, not the trigger, remembers
   it). Tests: Task 1 `hasUnsyncedListChanges_afterRename_isTrue`, Task 2 `syncIfNeeded_localChanges_syncsWithoutPoll`,
   Task 3 `offWifi_thenOnWifi_checksOnTheNextTrigger`.
3. **Room's first emission and a sync rewriting identical lists** must not trigger a check, or every app start and
   every sync would cost an extra request. Tests: Task 3 `firstListEmission_checksNothing`,
   `identicalListsAgain_checkNothing`.
4. **The lists flow fails** (a database error): the failure is logged by class name and the app-start trigger keeps
   working; nothing crashes. Test: Task 3 `listFlowFailure_isLogged_appStartStillChecks`.
5. **A paired import clears the sync state** (phase C): the next automatic check syncs from base 0 (a union, never
   deletions on the PC), with no poll. Test: Task 2 `syncIfNeeded_noState_syncsWithoutPoll`.

---

### Task 0: Platform probe (read-only, the Motorola)

- [ ] When the phone is connected (`ANDROID_SERIAL=ZY22MBNVB4`), record: `am get-standby-bucket com.rolla.musicplayer`,
  `cmd appops get com.rolla.musicplayer RUN_ANY_IN_BACKGROUND`, `dumpsys deviceidle whitelist | grep -i rolla`, and
  whether Wi-Fi is the active network (`dumpsys connectivity | grep -m3 -i "WIFI"`). Read-only; nothing installed.
- [ ] Ruling rule: a restricted bucket (45) or `RUN_ANY_IN_BACKGROUND: ignore` means the 15-minute worker may rarely
  run; that is recorded as a known limit (the foreground triggers still work), not a design change. Tasks 1–4 do not
  wait for the probe if the phone is away; Task 5 does.

### Task 1: Room v9 and "local list changes" (`:core:database`, `:core:data`)

**Files:** modify `core/database/.../entity/TagSyncStateEntity.kt`, `MusicDatabase.kt` (version 9),
`migration/Migrations.kt`; create `migration/Migration8To9.kt`, `core/database/schemas/.../9.json` (Room export);
modify `core/data/.../repository/TagSyncRepository.kt`, `TagSyncRepositoryImpl.kt`,
`core/sync/src/test/.../TagSyncEngineFakes.kt` (the fake repository implements the new method); tests
`TagSyncRepositoryImplTest.kt`, `core/database/src/androidTest/.../migration/MigrationTest.kt`.

**Interfaces — Produces:**
```kotlin
// TagSyncStateEntity: @ColumnInfo(name = "lists_hash") val listsHash: String? = null
val MIGRATION_8_9: Migration // ALTER TABLE tag_sync_state ADD COLUMN lists_hash TEXT
// TagSyncRepository:
/** True when the custom tag lists differ from what the last applied sync left, or when no sync was applied. */
suspend fun hasUnsyncedListChanges(): Boolean
```

- [ ] **Tests first** (Robolectric Room, the file's existing setup): `hasUnsyncedListChanges_neverSynced_isTrue`;
  `hasUnsyncedListChanges_afterApply_isFalse` (merged names with surrounding spaces and entries out of ID order, so the
  stored rows differ from the raw answer); `_afterRename_isTrue` (a TAG); `_afterSubTagCreate_isTrue`;
  `_afterDelete_isTrue`; `_afterClearSyncState_isTrue`; `_stateRowWithoutHash_isTrue` (`upsertState` with
  `listsHash = null`, as a v8 row migrates). Device: `migrate8To9_keepsTheStateRowWithNoHash` (a v8 state row and a
  queue row survive; `lists_hash` is null).
- [ ] **Implement.** `applySyncResult` stores `listsHash(checked.tags + checked.subTags)` in the state row (the rows it
  writes, so the hash matches what `currentTags()` returns later). `hasUnsyncedListChanges()` =
  `tagSyncDao.state()?.listsHash != listsHash(tagSyncDao.currentTags())`, on the IO dispatcher. `listsHash` (private,
  `TagSyncRepositoryImpl.kt`): SHA-256 lowercase hex of the rows sorted by `kind.name`, then `id`, each written
  `"${kind.name}\t$id\t$name\n"` (UTF-8). Consumer audit (check 2b): the four `TagSyncStateEntity(` call sites keep
  compiling through the default; `TagSyncState` (the model) does not change.
- [ ] **Can each fail?** Hashing the raw `merged` answer instead of the stored rows → `_afterApply_isFalse` RED; leaving
  names out of the hash → `_afterRename_isTrue` RED; hashing one kind only → `_afterSubTagCreate_isTrue` RED; not
  storing the hash → `_afterApply_isFalse` RED. Record the mutation run in the report.
- [ ] Verify: `./gradlew :core:data:testDebugUnitTest :core:database:testDebugUnitTest :core:sync:testDebugUnitTest
  spotlessCheck detekt` green; `9.json` exported; the device test compiles (`:core:database:compileDebugAndroidTestKotlin`)
  and is recorded **"compiled, not run"** until Task 5 runs it.

### Task 2: The check, `TagSyncEngine.syncIfNeeded()` (`:core:sync`)

**Files:** modify `core/sync/.../TagSyncEngine.kt`, `TagSyncEngineFakes.kt` (the fake API answers `revision` from a
settable result, may suspend on a gate, and counts calls); test `TagSyncEngineTest.kt`.

**Interfaces — Consumes:** `TagSyncRepository.hasUnsyncedListChanges()` (Task 1), `TagSyncApi.revision(endpoint,
token): ApiResult<RevisionResponse>` (exists). **Produces:**
```kotlin
/** One automatic check (Global Constraints, "The check"); null when nothing was needed or the phone is not paired. */
suspend fun syncIfNeeded(): SyncOutcome?
```

- [ ] **Tests first:** `syncIfNeeded_notPaired_returnsNullAndCallsNothing`; `syncIfNeeded_noState_syncsWithoutPoll`;
  `syncIfNeeded_localChanges_syncsWithoutPoll`; `syncIfNeeded_sameRevision_returnsNullAndSendsNothing`;
  `syncIfNeeded_revisionMoved_syncs`; `syncIfNeeded_pollUnreachable_endsAsSyncNowDoes` (rediscovery finds nothing →
  `PcNotReachable` in `lastOutcome`); `syncIfNeeded_upToDate_clearsAShownFailure` (last outcome `PcNotReachable`, poll
  says same revision → `lastOutcome` null); `syncIfNeeded_upToDate_keepsANewerOutcome` (the poll suspends on a gate; a
  `syncNow()` ends `PcBusy` meanwhile; release → `lastOutcome` stays `PcBusy`); a store or repository failure inside the
  check → `syncNow()` (never a throw).
- [ ] **Implement** in `TagSyncEngine`: read the pairing (`store.load()`), the state and `hasUnsyncedListChanges()`
  through `guarded` (a failure reads as "sync needed"); remember `last.value` before the poll and clear it with
  `last.compareAndSet(seen, null)` on "same revision". The poll runs outside the mutex (a read). KDoc says it is the
  automatic triggers' entry and must not be called inside `runExclusive`.
- [ ] **Can each fail?** Polling before the state checks → the two `withoutPoll` tests RED (poll count); a plain
  `last.value = null` → `keepsANewerOutcome` RED; comparing `!=` the wrong way → `sameRevision` RED.
- [ ] Verify: `./gradlew :core:sync:testDebugUnitTest spotlessCheck detekt` green.

### Task 3: The triggers (`:core:sync`)

**Files:** create `core/sync/.../TagSyncTriggers.kt` (with `PeriodicSyncCheck`), `core/sync/.../net/WifiCheck.kt`;
tests `TagSyncTriggersTest.kt`, `net/WifiCheckTest.kt` (Robolectric).

**Interfaces — Consumes:** `TagSyncEngine.syncIfNeeded()`, `TagSyncEngine.observePaired()`,
`CustomTagRepository.observeCustomTags(kind)`. **Produces:**
```kotlin
/** Keeps the 15-minute background check scheduled while paired. Task 4 binds the WorkManager implementation. */
interface PeriodicSyncCheck { fun schedule(); fun cancel() }

@Singleton
class TagSyncTriggers internal constructor(
    paired: Flow<Boolean>, lists: Flow<Any>, check: suspend () -> Unit, isOnWifi: () -> Boolean,
    periodic: PeriodicSyncCheck, scope: CoroutineScope, log: (String) -> Unit,
) {
    @Inject constructor(engine: TagSyncEngine, tags: CustomTagRepository, @ApplicationContext context: Context,
        periodic: PeriodicSyncCheck, @SyncScope scope: CoroutineScope) // lists = both kinds combined; Log.w("TagSync")
    /** Call once, from Application.onCreate. */
    fun start()
    /** The app came to the foreground (process start included): one check, on Wi-Fi only. */
    fun onAppStarted()
}
internal fun isOnWifi(context: Context): Boolean
```

- [ ] **Tests first** (virtual time, fakes for every seam): `appStarted_onWifi_checksOnce`;
  `appStarted_offWifi_checksNothing`; `offWifi_thenOnWifi_checksOnTheNextTrigger`; `listChange_checksAfter5s` (nothing
  at 4 999 ms, one check by 5 000 ms); `burstOfChanges_checksOnce`; `firstListEmission_checksNothing`;
  `identicalListsAgain_checkNothing`; `requestsDuringACheck_runOneMoreCheck` (two requests while a check runs → exactly
  one more, never overlapping); `checkFailure_isLogged_laterChecksRun`; `listFlowFailure_isLogged_appStartStillChecks`;
  `paired_schedules_unpaired_cancels`. `WifiCheckTest`: Wi-Fi → true; cellular → false; no active network → false.
- [ ] **Implement.** `start()` launches in `scope`: (1) `paired.distinctUntilChanged()` → `schedule()` / `cancel()`;
  (2) `lists.distinctUntilChanged().drop(1).debounce(5.seconds)` → request, with `catch` logging the class name; (3) one
  consumer of a `Channel<Unit>(Channel.CONFLATED)`: per request, if `isOnWifi()` then `check()`, any exception but
  cancellation logged by class name. `onAppStarted()` = `trySend`. `isOnWifi`:
  `getNetworkCapabilities(activeNetwork)?.hasTransport(TRANSPORT_WIFI) == true`, any exception → false.
- [ ] **Can each fail?** No `drop(1)` → `firstListEmission` RED; no `distinctUntilChanged` → `identicalListsAgain` RED;
  a rendezvous or unbounded channel → `requestsDuringACheck` RED; no Wi-Fi gate → `appStarted_offWifi` RED; no `catch`
  on the lists flow → `listFlowFailure` RED.
- [ ] Verify: `./gradlew :core:sync:testDebugUnitTest spotlessCheck detekt` green.

### Task 4: WorkManager, permissions and the app wiring (`:core:sync`, `:app`, build)

**Files:** modify `gradle/libs.versions.toml` (`work = "2.10.1"` or a newer 2.10.x patch;
`androidx-work-runtime-ktx`, `androidx-work-testing`), `core/sync/build.gradle.kts`, `core/sync/src/main/AndroidManifest.xml`
(`ACCESS_NETWORK_STATE` with a one-line comment), `core/sync/.../di/SyncModule.kt` (provides `PeriodicSyncCheck`),
`app/build.gradle.kts` (allowlist + dated comment), `app/.../RollaApp.kt`; create `core/sync/.../TagSyncWorker.kt`
(worker, its `@EntryPoint`, `WorkManagerPeriodicSyncCheck`); test `WorkManagerPeriodicSyncCheckTest.kt` (Robolectric,
`WorkManagerTestInitHelper` with a `SynchronousExecutor`).

**Interfaces — Consumes:** `PeriodicSyncCheck`, `TagSyncTriggers.start()/onAppStarted()`,
`TagSyncEngine.syncIfNeeded()`.

- [ ] **Tests first:** `schedule_enqueuesOneUnmeteredWorkEvery15Minutes` (unique work `tag-sync-check` ENQUEUED,
  `constraints.requiredNetworkType == UNMETERED`, `periodicityInfo.repeatIntervalMillis == 15 min`);
  `scheduleTwice_keepsTheFirstWork` (same work ID); `cancel_cancelsIt`. These run through the real WorkManager (extras
  rule 3). The worker itself is one call through Hilt's entry point; it is exercised on the phone in Task 5 (a JVM test
  would need a Hilt test application for one line: a stated test-level deviation).
- [ ] **Implement.** `TagSyncWorker(context, params) : CoroutineWorker`: `EntryPointAccessors.fromApplication(...)
  .tagSyncEngine().syncIfNeeded()`, then `Result.success()`. `WorkManagerPeriodicSyncCheck`:
  `enqueueUniquePeriodicWork("tag-sync-check", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<TagSyncWorker>(15, MINUTES).setConstraints(...))`
  and `cancelUniqueWork`. `RollaApp`: inject `TagSyncTriggers`; `start()` in `onCreate`; the existing process observer
  gains `onStart` → `onAppStarted()`.
- [ ] **Can each fail?** `REPLACE` → `scheduleTwice` RED (new ID); `CONNECTED` → the constraint assertion RED; a
  30-minute period → the interval assertion RED.
- [ ] Verify: `./gradlew :core:sync:testDebugUnitTest :app:testDebugUnitTest :app:checkReleaseManifestPermissions
  :app:checkReleaseNetworkLibraries checkNoNetwork spotlessCheck detekt :app:assembleRelease` green; quote the merged
  release manifest's new `uses-permission` lines (expected: `ACCESS_NETWORK_STATE` only).

### Task 5: Device gate and the walk (the Motorola, the owner)

- [ ] Task 0's probe, if not yet run. Then `:core:database:connectedDebugAndroidTest` (the v8 → v9 migration and the
  DAO tests) **run**, with the result line quoted; delete `build/outputs/androidTest-results/connected/` per the rules.
- [ ] **Ask before installing** over the user's app (`installBenchmark`); the install migrates the real database to v9.
- [ ] Walk (home Wi-Fi, YPS running; the owner's hands on the phone; **ask before** any registry write through YPS's
  loopback API, done as in phase C with `local-client.token`, nothing printed):
  1. The owner creates "zz-auto-test" on the phone and leaves Manage tags open → within ~5 s it is on the PC (checked
     read-only by the controller or on the owner's PC); the status line shows a new "Last synced".
  2. The controller renames it on the PC (registry write, asked) → the owner switches away from Rolla and back → the new
     name shows, with no "Sync with PC".
  3. Background: Rolla in the background; a PC-side rename (asked); the controller checks `dumpsys jobscheduler` for
     Rolla's job with an unmetered constraint (read-only), then forces it with `cmd jobscheduler run -f
     com.rolla.musicplayer <job id>` → the owner opens Manage tags → renamed.
  4. Wi-Fi off (the owner): a rename on the phone, then switch away and back → nothing sent, status line unchanged;
     Wi-Fi on, switch away and back → the rename reaches the PC.
  5. The owner stops YPS (their call) → switch back to Rolla → "PC not reachable"; start YPS → switch back → the
     "Last synced" line returns.
  6. Clean-up: the owner deletes "zz-auto-test" on the phone; the automatic sync carries the delete to the PC.
  7. Optional (the owner's call, it re-pairs): Unpair and pair again to see the notification-permission ask
     (ADR-029; a re-pairing's first sync is a union, Known Issues).
- [ ] Vault (controller): [[core-sync]], [[core-database]], [[core-data]], [[Custom tags]], [[Database Schema]],
  [[Network is allowed for LAN tag sync only]], [[Privacy first, LAN sync only]] (the new permission), `CLAUDE.md`
  (Room v9, automatic sync), [[Known Issues]], [[Backlog]], [[Timeline]], [[Changelog]], the phase D rulings ledger; hub:
  system note, changelog, roadmap step 3, the spec's § 6.2 (Wi-Fi only).

## After phase D

The tag sync roadmap ends here. The user commits phases C and D together.
