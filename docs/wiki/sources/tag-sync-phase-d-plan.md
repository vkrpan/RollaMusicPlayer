---
type: source
summary: "Tag sync phase D plan: automatic syncs at app start and resume, 5 s after a list change and every 15 minutes through WorkManager, on Wi-Fi only, through one check (syncIfNeeded) and a Room v9 hash of the lists last synced."
aliases: ["2026-11-26-tag-sync-phaseD-automatic-sync", "tag sync phase D"]
tags: [source, tag-sync, plan]
sources: []
updated: 2026-12-05
---
# Tag sync — phase D plan (automatic sync)

Tag sync phase D plan: automatic syncs at app start and resume, 5 s after a list change and every 15 minutes through
WorkManager, on Wi-Fi only, through one check (syncIfNeeded) and a Room v9 hash of the lists last synced.

Raw source: `docs/superpowers/plans/2026-11-26-tag-sync-phaseD-automatic-sync.md`; committed with phase C as `68ce865`
and walked with the real YPS ([[development-history]]). The last phase of [[tag-sync-roadmap]]. The user opted out of
further design questions, so the design calls below are Claude's, recorded in the plan.

- **Design calls:** a check skips the poll when it already knows a sync is needed; any poll answer except "same
  revision" leads to a full sync; an "up to date" poll clears a failure the status line shows (compare-and-set, so a
  newer outcome survives); Wi-Fi only means `TRANSPORT_WIFI` on the active network for the foreground triggers and
  `NetworkType.UNMETERED` for the worker, any Wi-Fi (home cannot be told apart without location); a 5 s debounce; no
  `hilt-work` (the worker reaches the engine through an `@EntryPoint`); automatic syncs are silent.
- **Task 0:** a read-only probe of the Motorola's standby bucket and background restrictions; a restricted bucket is
  a known limit, not a design change.
- **Task 1** ([[module-core-database]], Room v9): `tag_sync_state.lists_hash`, the SHA-256 of the lists the last
  applied sync stored; `TagSyncRepository.hasUnsyncedListChanges()` compares it with the lists now
  ([[module-core-data]]).
- **Task 2** ([[module-core-sync]]): `TagSyncEngine.syncIfNeeded()`: not paired → nothing; no state or local changes →
  `syncNow()`; otherwise poll `GET /tags/revision` and sync only when it moved. It must never run inside
  `runExclusive`.
- **Task 3:** `TagSyncTriggers` schedules or cancels the periodic check with the pairing, turns app start and resume
  and a debounced list change (first emission and identical lists ignored) into checks through a conflated channel,
  one at a time and only on Wi-Fi; failures are logged by class name.
- **Task 4:** WorkManager `work-runtime-ktx` 2.10.1; unique periodic work `tag-sync-check`, 15 minutes, `KEEP`,
  unmetered; `TagSyncWorker` always returns success; the release allowlist gains `ACCESS_NETWORK_STATE`; `RollaApp`
  starts the triggers and calls `onAppStarted()` on every foreground ([[module-app]]).
- **Task 5:** the v8 → v9 migration run on the Motorola, then a seven-step walk with a throwaway tag (Wi-Fi off and on,
  YPS stopped and started, a forced background job).
- **Review focus:** a poll that must not clear a newer outcome, a list change made off Wi-Fi, no check on Room's first
  emission or on identical lists, a failing lists flow, and the first automatic sync after a paired import (a union
  from base 0).

## Mentions
[[tag-sync]], [[module-core-sync]], [[module-core-database]], [[module-core-data]], [[module-app]],
[[offline-privacy-architecture]], [[custom-tags]], [[module-build-logic]]

## Related
[[tag-sync-roadmap]], [[tag-sync-phase-c-plan]]
