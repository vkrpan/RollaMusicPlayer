---
type: source
summary: "Tag sync phase A plan: the :core:sync module with private-address checks, certificate pinning, the pinned HTTPS API client, UDP discovery, the pairing store, and build checks that allow exactly this network use."
aliases: ["2026-11-17-tag-sync-phaseA-network", "tag sync phase A"]
tags: [source, tag-sync, plan]
sources: []
updated: 2026-12-05
---
# Tag sync — phase A plan (network foundation)

Tag sync phase A plan: the :core:sync module with private-address checks, certificate pinning, the pinned HTTPS API
client, UDP discovery, the pairing store, and build checks that allow exactly this network use.

Raw source: `docs/superpowers/plans/2026-11-17-tag-sync-phaseA-network.md`; committed as `2eff352`
([[development-history]]). First phase of [[tag-sync-roadmap]]; nothing calls the module until phase B.

- **Task 0, the platform probe:** before anything else, an instrumentation APK targeting 34 on the Motorola checks
  that UDP discovery is answered and that HTTPS reaches YPS with the expected certificate. The user's installed app is
  never touched; Gradle's test results (which hold the PC's address) are deleted afterwards.
- **Task 1, build checks** ([[offline-privacy-architecture]]): `checkReleaseManifestNoInternet` becomes
  `checkReleaseManifestPermissions`, an exact allowlist plus `INTERNET`, proven in both directions with a planted
  permission; `checkNoNetwork` allows `java.net.` / `javax.net.` imports only under `/core/sync/src/`.
- **Task 2:** `PrivateAddresses.isAllowed` compares raw bytes against IPv4 10/8, 172.16/12, 192.168/16, 169.254/16,
  127/8 and IPv6 `::1`, `fe80::/10`, `fc00::/7`; `Fingerprint` normalises to 64 lowercase hex (`keytool` is the test
  oracle); `PinnedTrustManager` pins the leaf certificate only.
- **Task 3:** `PinnedHttps` over `HttpsURLConnection` (resolve, refuse non-private, connect to the resolved literal;
  3 s connect, 10 s read, 4 MiB body cap); the `SyncWire` JSON codec (kotlinx `JsonElement`, no compiler plugin); and
  `YpsSyncApi` (`revision`, `sync`, `completePairing`) returning a sealed `ApiResult` with one case per status (401,
  403, 409 not seeded, 410, 429 with `Retry-After`, 5xx, malformed body, pin mismatch, refused address, unreachable).
  Errors carry the exception class name only, never a message that could hold the address.
- **Task 4:** `YpsDiscovery` broadcasts `NTK-YPS-DISCOVER 1` to port 47321 and collects distinct replies
  (`DiscoveredPc`); replies from public senders, other versions and echoes are ignored.
- **Task 5:** `SyncPairing` (its `toString` never shows the token) and `SyncPairingStore`, an `AtomicFile` in
  `noBackupFilesDir`; the vault's module note `core-sync` is created.
- **Review focus:** a host resolving to a public address, an HTML or empty 200, a fingerprint with colons or capitals,
  a PC that never answers, a spoofed or echoed discovery reply.

## Mentions
[[tag-sync]], [[module-core-sync]], [[offline-privacy-architecture]], [[module-build-logic]], [[module-app]],
[[module-core-model]], [[custom-tags]]

## Related
[[tag-sync-roadmap]], [[tag-sync-phase-b-plan]]
