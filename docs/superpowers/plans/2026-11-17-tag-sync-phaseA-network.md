# Tag sync phase A: network foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A tested `:core:sync` module that can find YPS on the LAN, talk to it over pinned HTTPS, pair, sync and poll
at the wire level, and store the pairing, with the build checks changed to allow exactly this network use.

**Architecture:** One new Android library module, `:core:sync`, with no UI. A pinned `HttpsURLConnection` transport
refuses non-private addresses and any certificate but the pinned one; a JSON codec (kotlinx.serialization `JsonElement`
API, no compiler plugin, like `CustomTagListJson`) maps the YPS wire format to Kotlin types; a status mapper turns HTTP
results into a sealed `ApiResult`; a UDP client discovers YPS; a small JSON file in `noBackupFilesDir` holds the
pairing. Nothing calls it yet: phase B adds the engine and the screens.

**Tech Stack:** Kotlin 2.2, Hilt 2.57.2, coroutines, kotlinx.serialization-json, JUnit 4, Robolectric 4.13 (store test
only), platform `javax.net.ssl` and `java.net`.

**Spec:** hub design `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 5.2, § 5.3, § 6.1, § 13; wire
format YPS `YoutubePlaylistService/YouTubePlaylistService Docs/04 API/Endpoints/Tag Sync API.md` (authoritative);
roadmap [[2026-11-17-tag-sync-roadmap]] (decisions 1 to 6 apply here).

## Global Constraints

- minSdk 24, targetSdk 34, compileSdk 36: unchanged. Do not raise targetSdk (Android 16's local-network restriction
  applies to apps targeting 36+; spec § 13).
- No HTTP client library. `retrofit2`, `okhttp3`, `com.google.firebase`, `io.ktor.client` stay forbidden everywhere;
  `java.net.` and `javax.net.` imports only under `core/sync/src/`.
- Base URL `https://<host>:<port>/api/v1`, default port **47321**; JSON camelCase; request bodies at most 4 MiB.
- Discovery datagram: ASCII `NTK-YPS-DISCOVER 1`; reply `{"service":"yps-tags","version":1,"port":<int>,"fingerprint":"<hex>"}`.
- Fingerprint: SHA-256 of the certificate's DER bytes, **64 lowercase hex characters**. Never CA validation.
- Allowed peer addresses (same as YPS): IPv4 `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`,
  loopback `127.0.0.0/8`; IPv6 `::1`, `fe80::/10`, `fc00::/7`.
- Pairing body `{code, deviceName, kind:"rolla"}`; device name 1 to 64 characters, no control characters.
- `MAX_CUSTOM_TAG_ID` = 999 999 999 (`:core:model`): a list or file-op ID outside 1..that is malformed; a counter outside 0..that is malformed (0 = no ID of that kind issued yet).
- Never log or write a token anywhere but the pairing file; never put the PC's address or fingerprint in the vault.
- Rules: [[Commits are user-triggered]], [[Device safety]] (`-s ZY22MBNVB4`), [[Subagents run on Opus]],
  [[Song in code, Tracks on screen]].

## Review Focus

1. **A typed or stored host that resolves to a public address** (or a name whose DNS answer is public): the transport
   refuses before opening a socket (`RefusedAddress`), and connects to the resolved literal, not the name again.
   Test: Task 3 `publicHost_isRefusedWithoutConnecting`.
2. **Something else listening on the port** (an HTML page, an empty 200, a truncated JSON): a malformed 2xx body is
   `ApiResult.Malformed`, never an exception out of the API. Test: Task 3 `htmlBody_isMalformed`.
3. **A fingerprint written with colons or capitals** (copied from `keytool`, or typed): normalised to 64 lowercase hex
   before pinning; anything else is rejected. Test: Task 2 `normalize_*`.
4. **A PC that accepts the connection but never answers:** the read timeout (10 s) turns it into `Unreachable`, off the
   main thread. Test: Task 3 `silentServer_isUnreachableAfterTimeout`.
5. **A discovery reply from a non-private sender, a wrong version, or an echo of our own datagram:** ignored.
   Test: Task 4 `parse_*`.

---

### Task 0: Probe the LAN from an app process on the Motorola (spec § 13)

The risk "an app targeting 34 on Android 16 cannot reach the LAN" decides whether anything else is worth building, so
it is probed first, from an instrumentation APK (it never touches the user's installed app).

**Files:**
- Create: `core/sync/build.gradle.kts`, `core/sync/src/main/AndroidManifest.xml` (empty manifest),
  `core/sync/src/androidTest/AndroidManifest.xml` (only `<uses-permission android:name="android.permission.INTERNET"/>`)
- Create: `core/sync/src/androidTest/kotlin/com/rolla/musicplayer/core/sync/LanProbeTest.kt`
- Modify: `settings.gradle.kts` (add `":core:sync"` to the core `include` block)

- [ ] **Step 1: Module skeleton.** `plugins { id("rolla.android.library"); id("rolla.android.hilt") }`, namespace
  `com.rolla.musicplayer.core.sync`, `testOptions { targetSdk = 34 }` (the test APK must target what the app targets),
  dependencies as in `core/tagio/build.gradle.kts` plus `project(":core:model")`, `project(":core:tagio")`,
  `androidTestImplementation(libs.androidx.junit)`. Run `./gradlew :core:sync:assembleDebug` → `BUILD SUCCESSFUL`.
- [ ] **Step 2: Write `LanProbeTest`** with two tests, each `assumeTrue` on the instrumentation arguments `ypsHost` and
  `ypsFingerprint` being present (so the suite is a no-op on CI):
  - `udpDiscovery_isAnswered`: send `NTK-YPS-DISCOVER 1` to `ypsHost:47321` **and** to `255.255.255.255:47321`;
    assert at least one reply within 3 s whose JSON has `"service":"yps-tags"` and the expected fingerprint. Record
    which of the two targets answered (log line `PROBE udp unicast=<bool> broadcast=<bool>`).
  - `https_reachesYps_andCertMatches`: `GET https://<ypsHost>:47321/api/v1/tags/revision` with a probe-only trust
    manager that records the leaf certificate and accepts it; assert status **401** (no token) and that the recorded
    leaf's SHA-256 equals `ypsFingerprint`.
- [ ] **Step 3: Read-only device check first:** `adb -s ZY22MBNVB4 shell dumpsys wifi | grep -m1 "mWifiInfo"` shows the
  phone on the home Wi-Fi (same subnet as the PC). Ask the user to run `--pairing-code` on the PC (no elevation) and read
  the address and fingerprint from it; do **not** paste either into a file.
- [ ] **Step 4: Run on the Motorola:**
  `ANDROID_SERIAL=ZY22MBNVB4 ./gradlew :core:sync:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.ypsHost=<pc address> -Pandroid.testInstrumentationRunnerArguments.ypsFingerprint=<fingerprint>`
  Expected: `2 tests completed`, both passed. The test APK is installed and removed by Gradle; the user's app is not
  touched. **Afterwards delete `core/sync/build/outputs/androidTest-results/connected/`**: Gradle's UTP log records the
  instrumentation arguments (the PC's address and fingerprint).
- [ ] **Step 5: Record the result** in the ledger and in [[Custom tags]] Progress (pass/fail, whether broadcast or only
  unicast was answered; no address). **If HTTPS fails, stop and report**: the remaining tasks depend on it. If only
  broadcast fails, continue: phase B makes the typed address the fallback.

### Task 1: Build checks allow exactly this network use

**Files:**
- Modify: `build.gradle.kts:42-81` (`forbiddenImports`, `checkNoNetwork`)
- Modify: `app/build.gradle.kts:153-187` (replace `checkReleaseManifestNoInternet`)
- Modify: `core/sync/src/main/AndroidManifest.xml` (add `INTERNET`), `app/build.gradle.kts` dependencies
  (`implementation(project(":core:sync"))`)

**Interfaces:**
- Produces: Gradle tasks `checkNoNetwork` (root) and `checkReleaseManifestPermissions` (`:app`, wired into `check`);
  the allowlist `allowedReleasePermissions` in `app/build.gradle.kts`.

- [ ] **Step 1: Capture today's permissions.** `./gradlew :app:processReleaseMainManifest` (or the variant's merge
  task), then list every `uses-permission` name in `app/build/intermediates/merged_manifest/release/**/AndroidManifest.xml`.
  The allowlist is exactly that list plus `android.permission.INTERNET` (expected today: `READ_MEDIA_AUDIO`,
  `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, plus whatever the merge adds, such as the app's own `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`;
  copy what the file says, not this line).
- [ ] **Step 2: Write the mutation check first.** Add `implementation(project(":core:sync"))` to `:app` (so its
  manifest merges), then add `android.permission.ACCESS_FINE_LOCATION` temporarily to
  `core/sync/src/main/AndroidManifest.xml` and `INTERNET`; run `./gradlew :app:checkReleaseManifestNoInternet` →
  it FAILS on `INTERNET` (the old rule). Keep the planted line for Step 4.
- [ ] **Step 3: Replace the task** with `checkReleaseManifestPermissions`: parse every
  `<uses-permission android:name="…">` (and `uses-permission-sdk-23`) from the merged release manifest, fail with
  `"Unexpected permission(s) in the release manifest: $offenders (allowed: Privacy first, LAN sync only)"` when any name
  is not in `allowedReleasePermissions`; same marker-file pattern as the old task; `check` depends on it.
- [ ] **Step 4: Verify both directions.** `./gradlew :app:checkReleaseManifestPermissions` → FAILS naming
  `android.permission.ACCESS_FINE_LOCATION` and not `INTERNET`. Remove the planted line → `BUILD SUCCESSFUL`.
- [ ] **Step 5: `checkNoNetwork`.** Keep `forbiddenImports` for every file; add a second rule: an import starting with
  `java.net.` or `javax.net.` fails unless the file's path (with `/` separators) contains `/core/sync/src/`. Remove the
  now-redundant `"java.net.HttpURLConnection"` entry. Verify: create a scratch `feature/settings/src/main/kotlin/…/Tmp.kt`
  with `import java.net.Socket` → `./gradlew checkNoNetwork` FAILS naming it; delete the scratch file → passes; the
  Task 0 probe (`javax.net.ssl` under `core/sync/src/androidTest`) passes.
- [ ] **Step 6: Gate:** `./gradlew check` → `BUILD SUCCESSFUL`. Stage; report ready to commit
  (`build: allow INTERNET for LAN tag sync only; exact release permission allowlist`).

### Task 2: Private addresses and fingerprint pinning

**Files:**
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/net/PrivateAddresses.kt`
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/net/Fingerprint.kt`
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/net/PinnedTrustManager.kt`
- Create: `core/sync/src/test/resources/yps-test.p12`, `other-test.p12`, `yps-test.sha256.txt`
- Test: `core/sync/src/test/kotlin/com/rolla/musicplayer/core/sync/net/PrivateAddressesTest.kt`, `FingerprintTest.kt`,
  `PinnedTrustManagerTest.kt`, `TestCertificates.kt` (loads the fixtures)

**Interfaces:**
- Produces: `object PrivateAddresses { fun isAllowed(address: InetAddress): Boolean }`;
  `object Fingerprint { fun normalize(text: String): String?; fun of(certificate: X509Certificate): String }`;
  `class PinnedTrustManager(expectedFingerprint: String) : X509TrustManager`; `class PinMismatchException : CertificateException`.

- [ ] **Step 1: Fixtures.** From the repo root (test-only keys; the password is not a secret):
  `keytool -genkeypair -alias yps -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA -dname "CN=yps-test" -validity 36500 -storetype PKCS12 -keystore core/sync/src/test/resources/yps-test.p12 -storepass test-only -keypass test-only`,
  the same for `other-test.p12` (`CN=other-test`), then
  `keytool -list -v -keystore core/sync/src/test/resources/yps-test.p12 -storepass test-only | grep "SHA256:"` and save
  that line's value (colon form, as printed) in `yps-test.sha256.txt`. `keytool` is the independent oracle for `of()`.
- [ ] **Step 2: Failing tests.**
  - `PrivateAddressesTest`: allowed `10.0.0.1`, `172.16.0.1`, `172.31.255.255`, `192.168.1.20`, `169.254.1.1`,
    `127.0.0.1`, `::1`, `fe80::1`, `fd12::1`; refused `172.32.0.1`, `8.8.8.8`, `100.64.0.1`, `224.0.0.1`,
    `2001:4860::8888`, `0.0.0.0`.
  - `FingerprintTest`: `normalize("AB:CD:…")` (the fixture's colon form) == its lowercase hex without colons;
    `normalize` of 64 lowercase hex returns it unchanged; `normalize` of 63 chars, of non-hex, of `""` → `null`;
    `of(yps-test certificate)` == `normalize(yps-test.sha256.txt)`.
  - `PinnedTrustManagerTest`: `checkServerTrusted([ypsCert], "EC")` passes for the yps fingerprint; throws
    `PinMismatchException` for `other-test`'s; throws for an empty chain; `getAcceptedIssuers()` is empty; the
    constructor rejects a non-normalised fingerprint (`IllegalArgumentException`).
- [ ] **Step 3:** Run `./gradlew :core:sync:testDebugUnitTest` → FAIL (unresolved references).
- [ ] **Step 4: Implement.** `isAllowed` compares raw address bytes against the ranges in Global Constraints (no
  `isSiteLocalAddress`, which misses `fc00::/7`); `of()` is SHA-256 of `certificate.encoded`, lowercase hex;
  `checkServerTrusted` pins **the leaf only** (`chain[0]`), ignoring the rest of the chain and `authType`;
  `checkClientTrusted` throws.
- [ ] **Step 5:** Run the tests → PASS. Stage; report ready to commit (`feat(sync): private address and certificate pinning`).

### Task 3: Pinned HTTPS transport, wire codec and API client

**Files:**
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/net/PinnedHttps.kt`
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/api/SyncWire.kt` (models + codec)
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/api/YpsSyncApi.kt` (client + `ApiResult`)
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/di/SyncModule.kt` (`@SyncIoDispatcher` qualifier
  bound to `Dispatchers.IO`, same pattern as `CoreDataIoDispatcher`)
- Test: `SyncWireTest.kt`, `YpsSyncApiTest.kt`, `TestHttpsServer.kt` (test helper) under
  `core/sync/src/test/kotlin/com/rolla/musicplayer/core/sync/api/`

**Interfaces:**
- Consumes: Task 2's `PrivateAddresses`, `Fingerprint`, `PinnedTrustManager`, `PinMismatchException`.
- Produces:
  ```kotlin
  data class SyncEndpoint(val host: String, val port: Int, val fingerprint: String)   // fingerprint normalised
  data class RevisionResponse(val revision: Long, val localFileOpsPending: Boolean)
  data class SyncRequest(val clientId: String, val baseRevision: Long, val lists: CustomTagListFile)
  data class SyncCounters(val tag: Long, val subTag: Long)
  enum class FileOpKind { REMAP, STRIP }
  data class FileOp(val kind: CustomTagKind, val op: FileOpKind, val from: Long, val to: Long?)   // to only for REMAP
  data class SyncResponse(val revision: Long, val lists: CustomTagListFile, val counters: SyncCounters, val fileOps: List<FileOp>)
  data class PairingResponse(val clientId: String, val token: String)
  sealed interface ApiResult<out T> {
      data class Ok<T>(val value: T) : ApiResult<T>
      data object Unauthorized : ApiResult<Nothing>                     // 401
      data class Forbidden(val error: String?) : ApiResult<Nothing>     // 403
      data object NotSeeded : ApiResult<Nothing>                        // 409
      data object PairingExpired : ApiResult<Nothing>                   // 410
      data class Rejected(val status: Int, val error: String?) : ApiResult<Nothing>   // 400, 413, 415, other 4xx
      data class RateLimited(val retryAfterSeconds: Long?) : ApiResult<Nothing>       // 429
      data object ServerError : ApiResult<Nothing>                      // 5xx
      data object Malformed : ApiResult<Nothing>                        // 2xx whose body does not decode
      data object PinMismatch : ApiResult<Nothing>
      data object RefusedAddress : ApiResult<Nothing>                   // host not private
      data class Unreachable(val reason: String) : ApiResult<Nothing>   // DNS, connect, timeout, reset
  }
  class YpsSyncApi @Inject constructor(transport: PinnedHttps) {
      suspend fun revision(endpoint: SyncEndpoint, token: String): ApiResult<RevisionResponse>
      suspend fun sync(endpoint: SyncEndpoint, token: String, request: SyncRequest): ApiResult<SyncResponse>
      suspend fun completePairing(endpoint: SyncEndpoint, code: String, deviceName: String): ApiResult<PairingResponse>
  }
  ```

- [ ] **Step 1: `TestHttpsServer`** (test code, not a library): an `SSLServerSocket` on `127.0.0.1:0` built from a
  fixture `.p12` (`KeyManagerFactory` + `SSLContext("TLS")`), serving one canned response per connection
  (`status`, `body`, optional headers, optional "accept and never answer"), and recording each request's method, path,
  `Authorization`, `Content-Type` and body. HTTP/1.1 with `Content-Length`, `Connection: close`.
- [ ] **Step 2: Failing codec tests (`SyncWireTest`).** Use the API note's shapes verbatim:
  - encode `SyncRequest("c1", 0, lists(tag 1 "Techno", subTag 2 "set"))` → parses back to
    `{"clientId":"c1","baseRevision":0,"tags":[{"id":1,"name":"Techno"}],"subTags":[{"id":2,"name":"set"}]}`.
  - decode the sync answer `{"revision":7,"tags":[…],"subTags":[…],"counters":{"tag":15,"subTag":3},"fileOps":[{"kind":"tag","op":"remap","from":3,"to":14},{"kind":"subTag","op":"strip","from":2}]}` → the matching `SyncResponse`.
  - decode returns `null` for: a remap without `to`, a strip **with** `to`, `kind:"genre"`, `op:"rename"`, an ID 0 or
    above 999 999 999, a missing `counters`, a string where a number belongs, `[]`, `""`, `<html>`.
  - decode `{"revision":3,"localFileOpsPending":true}`, `{"clientId":"c1","token":"t"}`; `errorMessage("{\"error\":\"registry not seeded\"}")` == `"registry not seeded"`, of `"oops"` → `null`.
- [ ] **Step 3: Failing client tests (`YpsSyncApiTest`)** against `TestHttpsServer` with the yps fixture and
  `SyncEndpoint("127.0.0.1", port, ypsFingerprint)`:
  - `revision_sendsBearerAndParses`: 200 `{"revision":5,"localFileOpsPending":false}` → `Ok`; the recorded request is
    `GET /api/v1/tags/revision` with `Authorization: Bearer tok`.
  - `sync_postsJsonBody`: 200 with the Step 2 answer → `Ok`; recorded `POST /api/v1/tags/sync`,
    `Content-Type: application/json`, body equals the encoded request.
  - `completePairing_sendsKindRolla`: body has `"kind":"rolla"`, `"deviceName":"Motorola edge 70"`, no `Authorization`.
  - status mapping: 401 → `Unauthorized`; 403 `{"error":"wrong code"}` → `Forbidden("wrong code")`; 409 → `NotSeeded`;
    410 → `PairingExpired`; 400/413/415 → `Rejected(status, error)`; 429 with `Retry-After: 120` → `RateLimited(120)`;
    500 → `ServerError`.
  - `htmlBody_isMalformed`: 200 `<html>…` → `Malformed`.
  - `wrongCertificate_isPinMismatch`: server on `other-test.p12` → `PinMismatch`, and the server recorded no request
    body (the handshake failed first).
  - `silentServer_isUnreachableAfterTimeout`: "accept and never answer", transport built with a 500 ms read timeout →
    `Unreachable`.
  - `publicHost_isRefusedWithoutConnecting`: `SyncEndpoint("8.8.8.8", …)` → `RefusedAddress` and no socket opened
    (assert through a transport seam: `PinnedHttps` takes `resolve: (String) -> InetAddress` and
    `open: (URL) -> HttpsURLConnection`, default to the real ones; the test's `open` fails the test if called).
  - `closedPort_isUnreachable`: a port nothing listens on → `Unreachable`.
- [ ] **Step 4:** Run → FAIL (unresolved references).
- [ ] **Step 5: Implement.**
  - `PinnedHttps.exchange(endpoint, method, path, token: String?, body: String?): HttpExchange` (`status`, `body`,
    `retryAfter`) on `@SyncIoDispatcher`: resolve the host, refuse unless `PrivateAddresses.isAllowed`, build the URL
    from the **resolved literal** (bracket IPv6), `SSLContext` with `PinnedTrustManager(endpoint.fingerprint)`, a
    hostname verifier returning `true` (a comment says why: the trust manager pinned the leaf, and the PC has no
    hostname), connect timeout 3 s, read timeout 10 s (constructor parameters for tests), read at most 4 MiB of body
    (more → `IOException`), read the error stream for non-2xx.
  - Map `SSLHandshakeException` whose cause chain holds `PinMismatchException` → `PinMismatch`; any other `IOException`
    → `Unreachable(exception class simple name)` (never the message: it can hold the address).
  - `SyncWire` decodes with `Json.parseToJsonElement` and explicit field checks; a missing or ill-typed field → `null`.
    Lists decode into `CustomTagListFile` without name validation (phase B's `applyImport` validates whole).
- [ ] **Step 6:** Run `./gradlew :core:sync:testDebugUnitTest` → PASS. Stage; report ready to commit
  (`feat(sync): pinned HTTPS client for the YPS tag sync API`).

### Task 4: Discovery client

**Files:**
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/net/YpsDiscovery.kt`
- Test: `core/sync/src/test/kotlin/com/rolla/musicplayer/core/sync/net/YpsDiscoveryTest.kt`

**Interfaces:**
- Consumes: `PrivateAddresses`, `Fingerprint`.
- Produces:
  ```kotlin
  data class DiscoveredPc(val host: String, val port: Int, val fingerprint: String)
  const val DISCOVERY_REQUEST = "NTK-YPS-DISCOVER 1"
  const val DEFAULT_SYNC_PORT = 47321
  internal fun parseDiscoveryReply(data: ByteArray, length: Int, sender: InetAddress): DiscoveredPc?
  class YpsDiscovery @Inject constructor(@SyncIoDispatcher dispatcher: CoroutineDispatcher) {
      suspend fun discover(
          target: InetAddress = InetAddress.getByName("255.255.255.255"),
          port: Int = DEFAULT_SYNC_PORT,
          timeoutMillis: Int = 1500,
      ): List<DiscoveredPc>   // distinct replies (host, port, fingerprint), in arrival order; @throws IOException when the request cannot be sent
  }
  ```

- [ ] **Step 1: Failing tests.**
  - `parse_validReply`: `{"service":"yps-tags","version":1,"port":47321,"fingerprint":"<64 hex>"}` from `192.168.0.10`
    → `DiscoveredPc("192.168.0.10", 47321, …)`.
  - `parse_*` → `null`: version 2; service `"other"`; port 0 and 65536; a 63-char fingerprint; non-JSON; our own request
    bytes `NTK-YPS-DISCOVER 1` (an echo); a valid reply from `8.8.8.8`.
  - `parse_uppercaseFingerprint_isNormalised`.
  - `discover_collectsLoopbackReply`: a test `DatagramSocket` on `127.0.0.1:0` answers each datagram equal to
    `DISCOVERY_REQUEST` (with or without a trailing `\n`) with a valid reply; `discover(target = 127.0.0.1, port = its port, timeoutMillis = 500)`
    returns exactly one `DiscoveredPc` when the responder sends the same reply twice, and both, in order, when one host sends two different fingerprints (a spoofed reply must not hide the genuine one; Task 4 review I1).
  - `discover_nothingAnswers_returnsEmptyAfterTimeout`: no responder → `emptyList()`, and the call returns in under 2 s.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3: Implement.** One `DatagramSocket()` with `broadcast = true`, send `DISCOVERY_REQUEST` as ASCII, then
  `receive` with `soTimeout` until the deadline, parsing each packet with `parseDiscoveryReply`; close the socket in
  `finally`; `SocketTimeoutException` or another `IOException` from `receive` ends the loop and returns what was collected; an `IOException` from creating the socket or sending propagates (Task 4 review I2); cancellation closes the socket.
- [ ] **Step 4:** Run → PASS. Stage; report ready to commit (`feat(sync): UDP discovery of the PC`).

### Task 5: Pairing store, Hilt wiring and the vault

**Files:**
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/pairing/SyncPairing.kt`
- Create: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/pairing/SyncPairingStore.kt`
- Modify: `core/sync/src/main/kotlin/com/rolla/musicplayer/core/sync/di/SyncModule.kt` (provide the store with
  `File(context.noBackupFilesDir, "tag-sync-pairing.json")`)
- Modify: `core/sync/build.gradle.kts` (`id("rolla.android.robolectric")` for this test;
  `implementation(libs.androidx.core.ktx)` for `AtomicFile`)
- Test: `core/sync/src/test/kotlin/com/rolla/musicplayer/core/sync/pairing/SyncPairingStoreTest.kt`
- Vault: create `docs/03 Modules/core-sync.md` (module note: purpose, key files, the rules above, "nothing calls it
  until phase B"); add it to `docs/03 Modules/Modules.md`; update [[Custom tags]] Progress, [[Privacy first, LAN sync only]]
  "How to apply" (the two checks as they now are), [[Release build fails on INTERNET permission]] (`status: superseded`
  with a line pointing at `checkReleaseManifestPermissions`), `CLAUDE.md` § Privacy Architecture's last sentence and
  the module list (add `:core:sync`), [[Backlog]] (phase B next).

**Interfaces:**
- Produces:
  ```kotlin
  data class SyncPairing(
      val host: String, val port: Int, val fingerprint: String,
      val clientId: String, val token: String, val deviceName: String,
  ) { val endpoint: SyncEndpoint; override fun toString(): String }   // toString never contains the token
  class SyncPairingStore(private val file: File) {
      suspend fun load(): SyncPairing?      // missing, unreadable or malformed → null
      suspend fun save(pairing: SyncPairing)  // atomic replace (androidx.core.util.AtomicFile)
      suspend fun clear()
  }
  ```

- [ ] **Step 1: Failing tests (Robolectric).** Round trip `save` then `load` equals; `load` of a missing file → `null`;
  of `{}`, of truncated JSON, of a fingerprint of the wrong length, of port 0 → `null`; `clear` then `load` → `null`;
  `save` twice keeps only the second; `toString()` does not contain the token value; the saved file contains no
  newline-separated secrets other than the one JSON object (read it back as text and parse it).
- [ ] **Step 2:** Run → FAIL. **Step 3:** Implement (JSON via `JsonElement`, like `CustomTagListJson`). **Step 4:** PASS.
- [ ] **Step 5: JVM gate:** `./gradlew spotlessCheck detekt lint testDebugUnitTest assembleRelease check` →
  `BUILD SUCCESSFUL`. Quote the result line in the ledger.
- [ ] **Step 6: Vault** (the files listed above). Cross-system impact: none (the hub already describes the client;
  report "phase A built" to the hub controller, who updates `docs/03 Systems/RollaMusicPlayer.md` and the NTK roadmap).
- [ ] **Step 7:** Stage; report ready to commit (`feat(sync): pairing store; docs: tag sync phase A`).

## Phase gate A → B (for the phase B plan)
- Every type in the Task 3 and Task 4 "Produces" blocks exists with these names; phase B consumes `YpsSyncApi`,
  `YpsDiscovery`, `SyncPairingStore`, `ApiResult` and `FileOp`.
- Phase B needs from the spec, and A provides: discovery with an owner-confirmed fingerprint (R4), `completePairing`
  (R5), `sync` with `baseRevision` and the decoded `fileOps` (R6), `revision` for the cheap poll (R11), every status of
  R12 as a distinct `ApiResult`.
- Task 0's result decides whether phase B's pairing screen leads with discovery or with the typed address.
