---
type: entity
summary: "LAN tag sync with the paired PC: pinned HTTPS client, UDP discovery, pairing store, the sync engine and the automatic-sync triggers; the only network code."
aliases: [":core:sync"]
tags: [module, sync, network]
sources: ["[[sources/claude-md]]", "[[sources/kotlin-developer-definition]]", "[[sources/code-reviewer-definition]]", "[[sources/test-runner-definition]]", "[[sources/ownership-map]]", "[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-a-plan]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/tag-sync-phase-d-plan]]"]
updated: 2026-12-05
---
# :core:sync

LAN tag sync with the paired PC: pinned HTTPS client, UDP discovery, pairing store, the sync engine and the
automatic-sync triggers; the only network code.

Built in tag sync phases A–D (2026-11-17 to 2026-11-27) on `feat/tag-sync` ([[tag-sync]], [[tag-sync-roadmap]],
[[development-history]]). It syncs the [[custom-tags]] lists with YouTubePlaylistService, the tag master on the
user's PC, under [[offline-privacy-architecture]]. `checkNoNetwork` allows `java.net` / `javax.net` imports only here
([[module-build-logic]]). No UI: the screens live in [[module-feature-tageditor]].

Contents (from the code, `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/`), by phase:
- **Phase A** ([[tag-sync-phase-a-plan]]):
  - `net/`: `PinnedHttps` over `HttpsURLConnection` (private peers only, connects to the resolved literal, 3 s/10 s
    timeouts, 4 MiB cap) with `PinnedTrustManager` (leaf SHA-256 pin; `PinMismatchException`), `PrivateAddresses`,
    `Fingerprint`, `YpsDiscovery` (UDP `NTK-YPS-DISCOVER 1`, port 47321).
  - `api/`: `YpsSyncApi` (`revision`, `sync`, `completePairing`) returning a sealed `ApiResult`, the `SyncWire` codec.
  - `pairing/`: the `PairingStore` interface and `SyncPairingStore`, an `AtomicFile` in `noBackupFilesDir`.
- **Phase B** ([[tag-sync-phase-b-plan]]): `TagSyncEngine` (one sync at a time behind a `Mutex`; compare-and-swap
  apply through [[module-core-data]]'s `TagSyncRepository`, up to three retries; rediscovery by the pinned fingerprint;
  `pair`, `unpair`), `SyncOutcome`, `DeviceName`; the `TagSyncApi` and `PcDiscovery` interfaces for fakes.
- **Phase C** ([[tag-sync-phase-c-plan]]): `TagSyncEngine.runExclusive` (a paired import waits for a running sync);
  `TagSyncNotifier`, the file-update notification, posted only when notifications are allowed and Manage tags is not
  in the foreground.
- **Phase D** ([[tag-sync-phase-d-plan]]): `TagSyncEngine.syncIfNeeded()`, the automatic check; `TagSyncTriggers`
  (app start and resume, a 5 s debounced list change, one check at a time, Wi-Fi only via `net/WifiCheck`) and
  `TagSyncWorker` (unique periodic work `tag-sync-check`, 15 minutes, unmetered; reaches the engine through an
  `@EntryPoint`, no `hilt-work`).

- **Depends on:** [[module-core-model]] and [[module-core-data]] (`core/sync/build.gradle.kts`), kotlinx
  serialization, WorkManager 2.10.1; [[module-core-testing]] for tests. [[module-app]] and [[module-feature-tageditor]]
  depend on it.
- **Sync state** (Room v8–v9: `tag_sync_state`, the per-song `sync_file_updates` queue, the hash of the lists last
  synced) lives in [[module-core-database]].
- **Manifest:** `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, all on the release allowlist.
- **Owner:** [[agent-kotlin-developer]] (since 2026-12-05; [[agent-module-ownership]]). [[agent-code-reviewer]]
  allows network code here and nowhere else; its tests use fakes (`TagSyncEngineFakes.kt`) and an in-process HTTPS
  server, never a real network. [[agent-test-runner]]'s first smoke run (2026-12-05) passed all 295 of its JVM tests.

## Related
[[tag-sync]], [[claude-md]], [[offline-privacy-architecture]], [[custom-tags]], [[module-core-data]],
[[module-core-database]], [[module-feature-tageditor]], [[module-build-logic]], [[multi-module-architecture]],
[[development-history]], [[agent-kotlin-developer]], [[agent-lifecycle]]
Vault: [[core-sync]], [[Network is allowed for LAN tag sync only]], [[Privacy first, LAN sync only]], [[A tag deleted on the phone is stripped from its files at once]], [[The app asks for notification permission after pairing]]

## Disagreements & open questions
- Resolved 2026-12-05: the module had no owner agent; [[claude-md]] and the [[ownership-map]] now give it to
  [[agent-kotlin-developer]].
- [[tag-sync-roadmap]]'s decision 1 lists `:core:database` and `:core:tagio` among its dependencies; the build file
  has neither (the engine reaches Room through `:core:data`). Code wins.
