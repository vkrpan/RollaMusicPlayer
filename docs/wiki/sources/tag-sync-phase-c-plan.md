---
type: source
summary: "Tag sync phase C plan: the PC's queued tag changes reach the files through an Apply banner with write consent, a shared SongTagRewriter, compare-and-swap queue removal, the notification, and the known gaps from A–B closed."
aliases: ["2026-11-19-tag-sync-phaseC-file-updates", "tag sync phase C"]
tags: [source, tag-sync, plan]
sources: []
updated: 2026-12-05
---
# Tag sync — phase C plan (file updates)

Tag sync phase C plan: the PC's queued tag changes reach the files through an Apply banner with write consent, a
shared SongTagRewriter, compare-and-swap queue removal, the notification, and the known gaps from A–B closed.

Raw source: `docs/superpowers/plans/2026-11-19-tag-sync-phaseC-file-updates.md`; committed with phase D as `68ce865`
and walked with the real YPS ([[development-history]]). Third phase of [[tag-sync-roadmap]].

- **Task 1** ([[module-feature-tageditor]]): Manage tags' delete loop becomes `SongTagRewriter` (copy, read the file's
  IDs, transform, write only if changed; `Written`, `Unchanged`, `CannotWriteFormat`, `Failed`, `NeedsRecovery` for
  the API 29 prompt). Delete and Apply both use it; every existing delete test passes unchanged.
- **Task 2** ([[module-core-database]], [[module-core-data]]): `completeFileUpdate` deletes a queue row only if it is
  unchanged since Apply read it, so a newer batch survives; a damaged row is dropped with a warning instead of
  blocking every sync; `Applied` reports `queuedSongs`.
- **Task 3** ([[module-core-model]]): `SongTagDiff.applyTo(inFile, known)` = per kind
  `(inFile − removed) ∪ (added ∩ known)`: a tag deleted on the phone is never written back, IDs the diff does not name
  are kept, and applying twice equals once.
- **Task 4:** the banner "Update N tracks for synced tag changes · Apply" while rows are pending; Apply asks for one
  batched write consent, rewrites each song, counts formats that cannot be written, keeps failed rows, and re-indexes
  the written songs. Declining keeps everything pending.
- **Task 5, the gaps:** `TagSyncEngine.runExclusive` lets a paired import wait for a running sync and then clear the
  sync state (an import can never be sent as deletions); a failed clear is retried and explained; the Unpair dialog
  warns that tags deleted since the last sync may return after a new pairing.
- **Task 6:** `TagSyncNotifier` posts "Update N tracks for synced tag changes" on a low-importance "Tag sync" channel
  after a sync that queued songs, only when notifications are already allowed and never while Manage tags is in the
  foreground; a tap opens Manage tags ([[module-core-sync]]).
- **Task 7:** YPS prints the fingerprint in groups of 4 (YPS repository, KI-29).
- **Task 8:** the device walk, a real strip end to end with a throwaway tag, the owner's hands on the phone.

## Mentions
[[tag-sync]], [[module-feature-tageditor]], [[module-core-database]], [[module-core-data]], [[module-core-model]],
[[module-core-sync]], [[module-app]], [[custom-tags]], [[module-core-tagio]]

## Related
[[tag-sync-roadmap]], [[tag-sync-phase-b-plan]], [[tag-sync-phase-d-plan]]

## Disagreements & open questions
- The plan says the app never asks for `POST_NOTIFICATIONS`. A later decision ("The app asks for notification
  permission after pairing", ADR-029 in the vault) overrides it: `MainActivity` asks once after a pairing on API 33+,
  and the permission is on the release allowlist ([[module-app]], [[offline-privacy-architecture]]). Code wins.
