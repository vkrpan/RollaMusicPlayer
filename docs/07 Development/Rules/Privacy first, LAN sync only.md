---
type: rule
status: active
date: 2026-11-15
source: "user, 2026-11-15: remove the offline rule from all docs; keep the privacy part (no analytics, trackers or cloud); LAN tag sync with the PC (YouTubePlaylistService)"
tags: [privacy, network, product]
related: ["[[Rules]]", "[[Network is allowed for LAN tag sync only]]", "[[Offline and privacy first]]", "[[Release build fails on INTERNET permission]]", "[[Permissions]]", "[[Custom tags]]"]
---

# Privacy first, LAN sync only

**Rule:** Rolla Music collects nothing. Its **only** network traffic is custom tag list sync with the user's own paired PC on the home network.
- **Allowed:** HTTPS to the paired YouTubePlaylistService (YPS) on a private address, with its certificate pinned, and the UDP broadcast that finds it. This needs `INTERNET`.
- **Never:** analytics, crash reporting, tracking SDKs, cloud services, accounts, streaming, or online artwork, lyrics or metadata lookups. No HTTP client library: the platform `HttpsURLConnection` is enough.
- All other data stays on the device: Room, DataStore, app-specific caches.
- **The app works fully without the PC.** Sync is shown only as a "last synced" line and a pending file-updates banner, never as a blocking loading state.
- Permissions: `READ_MEDIA_AUDIO` (13+) or `READ_EXTERNAL_STORAGE` (older). `WRITE_EXTERNAL_STORAGE` (maxSdk 28) is asked only at the point of a tag write. `INTERNET` is declared by `:core:sync` (tag sync phase A, 2026-11-17) and is the only network permission.

**Why:** privacy by design is still the product's identity. The user wants tags created on the PC (YPS, AudioFileExplorer) to reach the phone automatically ([[Network is allowed for LAN tag sync only]]).

**How to apply:**
- Reject any dependency, feature or permission that talks to anything other than the paired PC, or that collects data.
- All network code lives in [[core-sync]]. Two build checks enforce it (both in `./gradlew check`):
  - `checkNoNetwork` (root): `retrofit2`, `okhttp3`, `com.google.firebase` and `io.ktor.client` imports fail everywhere; `java.net.` and `javax.net.` imports fail unless the file's repo-relative path starts with `core/sync/src/`. It scans import lines only.
  - `checkReleaseManifestPermissions` (`:app`): any permission in the merged release manifest that is not on the exact allowlist in `app/build.gradle.kts` fails the build. Adding a permission means adding it there on purpose. It replaced `checkReleaseManifestNoInternet` ([[Release build fails on INTERNET permission]], superseded).
  - `checkReleaseNetworkLibraries` (`:app`): a network-library module (Retrofit, OkHttp, Ktor, Firebase, Volley, Apache HttpComponents groups) on the release runtime classpath fails the build, except OkHttp pulled in by Coil alone. Coil's `ImageLoader` refuses `http`/`https` data, so OkHttp is never used for network loads.
- Network code talks only to private or loopback addresses and pins the PC's certificate fingerprint; it never logs an address, a fingerprint or a token.
- Features that need a dangerous permission are still judged case by case ([[Equaliser visualizer rejected]]).
- Replaces [[Offline and privacy first]].
