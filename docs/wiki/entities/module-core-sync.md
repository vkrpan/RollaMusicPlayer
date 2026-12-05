---
type: entity
summary: "LAN tag sync with the paired PC: pinned HTTPS client, UDP discovery, pairing store and the sync engine; the only network code."
aliases: [":core:sync"]
tags: [module, sync, network]
sources: ["[[sources/claude-md]]", "[[sources/kotlin-developer-definition]]", "[[sources/code-reviewer-definition]]", "[[sources/test-runner-definition]]"]
updated: 2026-12-05
---
# :core:sync

LAN tag sync with the paired PC: pinned HTTPS client, UDP discovery, pairing store and the sync engine; the only network code.

Built in tag sync phases A–D (2026-11-17 to 2026-11-27) on `feat/tag-sync` ([[development-history]]). It syncs the
[[custom-tags]] lists with YouTubePlaylistService, the tag master on the user's PC, under
[[offline-privacy-architecture]]. `checkNoNetwork` allows `java.net` / `javax.net` imports only here
([[module-build-logic]]).

Contents (from the code, `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/`):
- `net/`: `PinnedHttps` over `HttpsURLConnection` with `PinnedTrustManager` (certificate fingerprint pin;
  `PinMismatchException`), `PrivateAddresses` (private hosts only), `YpsDiscovery` (UDP), `WifiCheck`, `Fingerprint`.
- `api/`: `TagSyncApi` and `YpsSyncApi`, the wire types in `SyncWire`.
- `pairing/`: `PairingStore` / `SyncPairingStore` (an `AtomicFile`).
- `TagSyncEngine`: exports the lists and applies the sync result through [[module-core-data]]
  (`CustomTagRepository`, `TagSyncRepository`).
- `TagSyncTriggers` and `TagSyncWorker`: automatic syncs at app start and resume, on a list change, and a 15-minute
  WorkManager check while paired, on Wi-Fi only (phase D).
- `TagSyncNotifier`: the file-update notification (phase C).

- **Depends on:** [[module-core-model]], [[module-core-data]], kotlinx serialization, WorkManager.
- **Sync state** (Room v8–v9: tag sync state, the per-song file-update queue, the hash of the lists last synced) lives
  in [[module-core-database]].
- **Owner:** [[agent-kotlin-developer]] (since 2026-12-05; [[agent-module-ownership]]). [[agent-code-reviewer]]
  allows network code here and nowhere else; its tests use fakes (`TagSyncEngineFakes.kt`), never a real network.
  [[agent-test-runner]]'s first smoke run (2026-12-05) passed all 295 of its JVM tests.

## Related
[[claude-md]], [[offline-privacy-architecture]], [[custom-tags]], [[module-core-data]], [[module-core-database]],
[[module-build-logic]], [[multi-module-architecture]], [[development-history]], [[agent-kotlin-developer]],
[[agent-lifecycle]]

## Disagreements & open questions
- Resolved 2026-12-05: the module had no owner agent; [[claude-md]] and the [[ownership-map]] now give it to
  [[agent-kotlin-developer]].
