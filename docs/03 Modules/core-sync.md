---
type: module
status: active
gradle: ":core:sync"
code: "core/sync"
owners: ["[[kotlin-developer]]"]
tags: [module, custom-tags, sync, network]
related: ["[[Modules]]", "[[Custom tags]]", "[[Privacy first, LAN sync only]]", "[[Network is allowed for LAN tag sync only]]", "[[2026-11-17-tag-sync-roadmap]]", "[[2026-11-17-tag-sync-phaseA-network]]"]
---

# core-sync

`:core:sync` is the **only** module with network code: the client side of the LAN tag sync with the PC
(YouTubePlaylistService, "YPS"). It was created by tag sync phase A (2026-11-17); phase B (2026-11-18) added the
engine below, used by Manage tags and the pairing screen in [[feature-tageditor]]. It has no UI. It depends on
`:core:model` and `:core:data`. The wire format is authoritative in YPS's vault
(`YouTubePlaylistService Docs/04 API/Endpoints/Tag Sync API.md`); the cross-system contract is the hub note
`../docs/04 Integration/Contracts/NTK Tag Sync API.md`.

- **`net/PrivateAddresses`:** `isAllowed(InetAddress)`, the same ranges YPS serves: IPv4 10/8, 172.16/12, 192.168/16,
  169.254/16, 127/8; IPv6 `::1`, `fe80::/10`, `fc00::/7`. Compared on raw bytes (`isSiteLocalAddress` misses
  `fc00::/7`). A mapped literal such as `::ffff:192.168.1.20` resolves to an `Inet4Address` and is judged by its IPv4 part; only an
  `Inet6Address` built from raw mapped bytes is refused (fails safe).
- **`net/Fingerprint`:** `of(cert)` = SHA-256 of the DER bytes, 64 lowercase hex; `normalize(text)` accepts colons,
  capitals and surrounding spaces and returns null for anything else.
- **`net/PinnedTrustManager`:** pins the **leaf** certificate only; any other certificate throws
  `PinMismatchException` (a `CertificateException`). Never CA validation.
- **`net/PinnedHttps`:** refuses a non-private address before opening a socket and connects to the **resolved
  literal**. A fresh `SSLContext` per exchange (a shared one could resume a session negotiated under an old pin).
  Connect 3 s, read 10 s, response bodies capped at 4 MiB. Provided by `SyncModule` (`@Provides`), because its test
  seams are function types.
- **`api/SyncWire` + `api/YpsSyncApi`:** `revision`, `sync`, `completePairing` → a sealed `ApiResult` (`Ok`,
  `Unauthorized` 401, `Forbidden` 403, `NotSeeded` 409, `PairingExpired` 410, `Rejected` 400/413/415, `RateLimited`
  429 with `Retry-After`, `ServerError` 5xx, `Malformed`, `PinMismatch`, `RefusedAddress`, `Unreachable`). It never
  throws except `CancellationException`. Bodies over 4 MiB → `Rejected(413)` without connecting; a pairing code that
  is not 6 digits or a device name outside 1..64 characters or with control characters → `Rejected(400)` without
  connecting. List and file-op IDs must be 1..`MAX_CUSTOM_TAG_ID`; counters 0..that (YPS sends 0 for a kind it never
  issued).
- **`net/YpsDiscovery`:** sends `NTK-YPS-DISCOVER 1` (broadcast by default) to 47321 and returns the **distinct**
  replies (host, port, fingerprint) in arrival order, so a spoofed reply from the PC's address cannot hide the genuine
  one. Replies from non-private senders, other versions or services are ignored. A failure to create the socket or
  send throws `IOException` ("could not send"); receive errors end the wait. Cancelling closes the socket at once.
  YPS answers each sender at most once a second: space retries by at least 1 s.
- **`pairing/SyncPairingStore`:** one `SyncPairing` (host, port, normalised fingerprint, clientId, token, device name)
  as JSON (`"version":1`) in `noBackupFilesDir/tag-sync-pairing.json`, so Android backup never copies it. That file
  is the **only** place the token is written. `load()` returns null for a missing or invalid file and never throws or
  logs. `save()` writes through `androidx.core.util.AtomicFile`, reads the result back and, if it was not replaced,
  removes only the `.new` temp file and throws `IOException`: **it never deletes or truncates a valid pairing.**
  A mutex serialises the operations; IO runs on `@SyncIoDispatcher`.
- **Redaction:** `SyncEndpoint`, `DiscoveredPc`, `PairingResponse` and `SyncPairing` print `***` for host,
  fingerprint and token; `net/HttpExchange` prints only the status, the body length and a numeric `Retry-After` (a
  `/pairing/complete` body holds the token). No code here logs an address, a fingerprint, a token or an exception message (class names
  only).
- **Owner agent(s):** [[kotlin-developer]] (since 2026-12-05, [[Lifecycle agents beside module owners]]; no
  dedicated sync agent).
- **Features:** [[Custom tags]] (LAN sync). **Rules:** [[Privacy first, LAN sync only]].

## Build checks
- `checkNoNetwork` (root): `retrofit2`, `okhttp3`, `com.google.firebase`, `io.ktor.client` imports fail everywhere;
  `java.net.` and `javax.net.` imports fail unless the file's repo-relative path starts with `core/sync/src/`. Only
  import lines are scanned: a fully-qualified use without an import is not caught.
- `checkReleaseManifestPermissions` (`:app`, part of `check`): every `uses-permission` in the merged release manifest
  must be on the exact allowlist in `app/build.gradle.kts` (the 8 the app already had plus `INTERNET`,
  `POST_NOTIFICATIONS` and `ACCESS_NETWORK_STATE`). It replaced
  `checkReleaseManifestNoInternet` ([[Release build fails on INTERNET permission]]).
- `checkReleaseNetworkLibraries` (`:app`, part of `check`): fails when the release runtime classpath holds a module of
  `com.squareup.retrofit2`, `com.squareup.okhttp3`, `io.ktor`, `com.google.firebase`, `com.android.volley` or
  `org.apache.httpcomponents` (or a subgroup), with one exact exception: `com.squareup.okhttp3:okhttp` when only Coil
  requires it. Coil loads local artwork; the app's `ImageLoader` (`RollaApp`) also refuses `http`/`https` data through
  `NetworkImageRefusedInterceptor`, so Coil can never load from the network even with `INTERNET` granted.

## Testing gotchas
- **Robolectric and real TLS in one module:** Robolectric installs Conscrypt as a JVM-wide security provider, which
  broke the JVM HTTPS tests (`SocketException`) whenever a Robolectric test ran first in the same JVM.
  `core/sync/src/test/resources/robolectric.properties` sets `conscryptMode=OFF` for the whole module; keep it.
- **`AtomicFile` on the Windows unit-test JVM** cannot replace an existing file (`File.renameTo`), so the JVM
  save-twice test accepts "replaced, or `IOException` with the old pairing kept"; the real replace is checked on the
  phone by `SyncPairingStoreDeviceTest`.
- **Device runs with instrumentation arguments** (`LanProbeTest` takes `ypsHost` and `ypsFingerprint`): Gradle's UTP
  log records them, so delete `core/sync/build/outputs/androidTest-results/connected/` after every run.
- `TestHttpsServer` (test code) is a minimal HTTPS/1.1 server on `SSLServerSocket` with the `.p12` fixtures (test-only
  keys, password `test-only`); `yps-test.sha256.txt` comes from `keytool`, the independent oracle for `Fingerprint.of`.

## Changes
- 2026-11-17 (tag sync phase A, Tasks 0–5): module created; LAN probe (passed on the Motorola: HTTPS 401 with the
  pinned fingerprint, UDP unicast and broadcast answered); build checks; pinning; API client; discovery; pairing store.
- 2026-11-18 (tag sync phase B, Task 4 and the final fix wave): **`TagSyncEngine`** (`@Singleton`): `syncNow()` is single
  flight (a call during a running sync joins it); base = the stored revision; `ListsChanged` re-exports and retries from
  the same base, at most 3 times (then `PcBusy`); `Unreachable`/`RefusedAddress` rediscover on the paired port and accept
  only a reply with the pinned fingerprint, saving the new host only after the retry succeeds; any unexpected exception
  ends the run as `Rejected` (class name logged only). `pair(pc, code)` completes the pairing, saves it and clears the
  sync state under `NonCancellable`, then runs the first sync (base 0). `unpair()` clears the pairing and the sync state
  (pending file updates kept). `isSyncing`, `observePaired()`, `lastOutcome`. `SyncOutcome`: `Synced(newCount, at)`,
  `NotPaired`, `PcNotReachable`, `PairingInvalid` (401, clientId 403, pin mismatch), `PcNotSetUp` (409), `PcBusy` (429,
  5xx, three `ListsChanged`), `Rejected`. `PairOutcome`: `Paired`, `WrongCode`, `CodeExpired`, `TooManyAttempts`,
  `PcNotSetUp`, `PcNotReachable`, `Failed`. Interfaces `TagSyncApi`, `PcDiscovery` (+ `discoverAt(host)` for a typed
  address, refusing a non-private result before sending), `PairingStore` for fakes; `deviceName(Build.MODEL)`.
  `YpsDiscovery` is a `@Singleton` that spaces every discovery request app-wide by 1 200 ms (it waits, never fails;
  YPS answers each sender at most once a second, timed on arrival, so the margin absorbs Wi-Fi jitter). Device
  (owner walk with the real PC, 2026-11-18): pair, first and second sync, unpair passed; `PinMismatchOnDeviceTest` 2/2
  (a wrong pin is refused by the phone's Conscrypt client; the right one reaches YPS).
- 2026-11-26 (tag sync phase C, Tasks 2, 5, 6 and the final fix wave): `SyncOutcome.Synced(newCount, at, queuedSongs)`
  (the songs the answer queued for a file update). **`runExclusive(block)`** runs `block` under the engine's sync mutex
  (`mutex.withLock`, **not reentrant**: never call `syncNow`, `pair`, `unpair` or `runExclusive` inside it); Apply's
  per-song write and the paired import's `clearSyncState` run under it, so no sync plans between a file write and its
  links. `onSyncEnded` runs once per run, inside a catch. **`TagSyncNotifier`**: when a sync from outside Manage tags
  queues songs (`queuedSongs > 0`), posts "Update N tracks for synced tag changes" (N = the queue's total pending count
  after the sync) on channel `tag_sync` ("Tag sync", low importance), id 2001; the tap opens `rollamusic://managetags`.
  No permission was added: without `POST_NOTIFICATIONS` it posts on API ≤ 32 only and is a no-op on 33+. Device
  (Motorola, Android 16, 2026-11-26): nothing posted, as planned; the deep link from Home opens Manage tags.
- 2026-12-02 (hub NTK-KI-14, [[A tag deleted on the phone is stripped from its files at once]]): a sync answer never
  carries the phone's own delete strip (YPS filters ops by origin). Nothing in this module handles that: Manage tags'
  delete has already stripped the files before the sync. The accepted gap is YPS rulings Y10/Y5.1 (a joined tag kept
  by YPS is not given back to the files the delete stripped). Pinned by `TagFileUpdatePlannerTest.ownDelete_*`; the
  owner walk on the phone passed (a deleted throwaway tag left the file, and the next sync queued nothing).
- 2026-11-26 ([[The app asks for notification permission after pairing]]): the manifest declares
  `POST_NOTIFICATIONS` (on the release allowlist); Manage tags asks for it on API 33+ when a pairing hands back
  "Paired with your PC". The notifier is unchanged: it still checks the permission before every post.
- 2026-11-26 (tag sync phase D, automatic sync; [[2026-11-26-tag-sync-phaseD-automatic-sync]]; reviewed;
  device-walked 2026-11-26/27; rulings [[2026-11-26-tag-sync-phaseD-automatic-sync rulings]]):
  - **`TagSyncEngine.syncIfNeeded(): SyncOutcome?`**, the one automatic check: not paired → null (no network); no sync
    state or `hasUnsyncedListChanges()` → `syncNow()` (no poll); else `GET /tags/revision` (inside `guarded`): the
    stored revision → null, and a failure the status line showed is cleared by compare-and-set on the outcome seen
    before the poll; anything else (moved, 401, unreachable, a throw) → `syncNow()`. Never inside `runExclusive`.
  - **`TagSyncTriggers`** (`@Singleton`, started from `RollaApp.onCreate`; `onAppStarted()` from the process
    lifecycle's `onStart`): app start/resume and a list change (both lists combined, Room's first emission and
    identical lists ignored, debounced **5 s**; sent only when `hasUnsyncedListChanges()` is true then, or throws, so a
    sync's own apply triggers nothing — walk fix W1, 2026-11-26: after a background worker run that follow-up poll hit
    Android's network block on the cached process and left "PC not reachable") send a request to a conflated channel;
    one consumer runs the check only
    if `isOnWifi` (`net/WifiCheck.kt`: the active network has `TRANSPORT_WIFI`). It schedules the periodic check while
    paired and cancels it on unpair. Every failure is logged by class name and never stops later checks.
  - **`TagSyncWorker`** (`CoroutineWorker`, engine through a Hilt `@EntryPoint`, no `hilt-work`): unique periodic work
    `tag-sync-check`, 15 min, `KEEP`, `NetworkType.UNMETERED`, plus its own Wi-Fi gate (`runPeriodicCheck`); always
    `Result.success()`. WorkManager `work-runtime-ktx` 2.10.1 (Glance had pulled 2.7.1), default initializer.
  - `ACCESS_NETWORK_STATE` declared here and on the release allowlist; the app manifest's old `tools:node="remove"` on
    it is gone. Automatic syncs are silent: failures show only in Manage tags' status line.
  - Device (Motorola, Android 16, benchmark build, owner's walk with the real PC): a tag created on the phone reached
    the PC with no manual sync; a PC rename arrived on resume; with Rolla in the background the 15-minute worker
    pulled a PC rename (job `tag-sync-check` in `dumpsys jobscheduler`, NOT_METERED); with Wi-Fi off nothing was sent,
    and back on Wi-Fi the change synced on resume; YPS stopped → "PC not reachable", started → "Last synced"; a delete
    on the phone reached the PC. After the W1 fix a background run ended with no `W TagSync` line (before it:
    `discovery failed: IOException` 8 s after the worker). Widget unchanged on WorkManager 2.10.1.
