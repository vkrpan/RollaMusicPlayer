---
type: source
summary: "Tag sync phase B plan: Room v8 sync state and file-update queue, the compare-and-swap apply in TagSyncRepository, TagSyncEngine with pairing, and the pairing screen, Manage tags menu and status line."
aliases: ["2026-11-18-tag-sync-phaseB-pair-and-sync", "tag sync phase B"]
tags: [source, tag-sync, plan]
sources: []
updated: 2026-12-05
---
# Tag sync — phase B plan (pair and sync by hand)

Tag sync phase B plan: Room v8 sync state and file-update queue, the compare-and-swap apply in TagSyncRepository,
TagSyncEngine with pairing, and the pairing screen, Manage tags menu and status line.

Raw source: `docs/superpowers/plans/2026-11-18-tag-sync-phaseB-pair-and-sync.md`; committed as `5a99b72` and walked
with the real YPS ([[development-history]]). Second phase of [[tag-sync-roadmap]]; no file is written in this phase.

- **Task 1** ([[module-core-model]]): `FileOp` and `FileOpKind` move into the model; `SongTagDiff`, `TagSyncState`
  and `TagFileUpdatePlanner.plan`, which turns ops into per-song diffs composed onto pending ones (a chain `14→15`
  then `3→14` ends right).
- **Task 2** ([[module-core-database]], Room v8): tables `tag_sync_state` (one row: revision, last synced time, new
  count) and `sync_file_updates` (one row per song, per-kind removed and added ID lists, cascading on song delete);
  `TagSyncDao.applySync` compares the current lists with the ones sent and writes lists, counters, state and queue in
  one transaction, or nothing.
- **Task 3** ([[module-core-data]]): `TagSyncRepository.applySyncResult` validates the merged lists like an import,
  plans the file updates and returns `Applied(newCount)`, `ListsChanged` or `InvalidLists`; `clearSyncState` keeps
  the queue.
- **Task 4** ([[module-core-sync]]): `TagSyncEngine` behind a `Mutex` (one sync at a time): export, sync, apply;
  `ListsChanged` retries from the same base up to three times; an unreachable PC is rediscovered by its pinned
  fingerprint and retried once. Outcomes: `Synced`, `NotPaired`, `PcNotReachable`, `PairingInvalid`, `PcNotSetUp`,
  `PcBusy`, `Rejected`. `pair` saves the pairing and runs a first sync from base 0; `unpair` waits for a running sync.
  `TagSyncApi` and `PcDiscovery` interfaces let tests use fakes; `deviceName` cleans `Build.MODEL`.
- **Task 5** ([[module-feature-tageditor]], `managetags/pairing`): the pairing screen finds PCs (or takes a typed
  address), shows the full fingerprint in 16 groups of 4 for comparison with the PC, and takes the 6-digit code.
- **Task 6:** Manage tags ⋮ gets "Pair with PC", "Sync with PC" (a progress indicator while syncing) and "Unpair";
  a status line ("Last synced 14:32 · 2 new tags", "PC not reachable", "Not paired with a PC"); route `PairWithPc`,
  mini-player hidden ([[module-app]]).
- **Task 7:** the device walk with YPS by the owner, plus an on-device wrong-fingerprint test.
- **Review focus:** a tag created during a sync, an app death between YPS's merge and the phone's apply, a moved PC,
  two batches before an Apply, a double tap and Unpair during a sync.

## Mentions
[[tag-sync]], [[module-core-model]], [[module-core-database]], [[module-core-data]], [[module-core-sync]],
[[module-feature-tageditor]], [[module-app]], [[custom-tags]], [[one-ui-design-system]], [[song-not-track]]

## Related
[[tag-sync-roadmap]], [[tag-sync-phase-a-plan]], [[tag-sync-phase-c-plan]]
