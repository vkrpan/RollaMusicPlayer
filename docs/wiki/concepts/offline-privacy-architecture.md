---
type: concept
summary: "Privacy first, LAN sync only: local data, no analytics, and one network link, tag-list sync with the paired PC."
aliases: ["Privacy first, LAN sync only", "Offline & Privacy Architecture", "Offline and privacy first"]
tags: [architecture, privacy, network]
sources: ["[[sources/claude-md]]"]
updated: 2026-12-02
---
# Privacy first, LAN sync only

Privacy first, LAN sync only: local data, no analytics, and one network link, tag-list sync with the paired PC.

Rolla Music was fully offline until 2026-11-15, when the rule became "privacy first, LAN sync only" ([[claude-md]]).
The only network traffic allowed is [[custom-tags]] list sync with the user's paired PC (YouTubePlaylistService) on
the home network. Everything else works with no connection.

- **One network link:** HTTPS to the paired PC with a pinned certificate. All network code lives in
  [[module-core-sync]]; the platform `HttpsURLConnection` is used, no HTTP client libraries.
- **Build enforcement** ([[module-build-logic]]; confirmed in `app/build.gradle.kts`):
  - `checkNoNetwork` allows `java.net` / `javax.net` imports only under `core/sync/src/`.
  - `checkReleaseManifestPermissions` fails on any release permission outside an exact allowlist (`INTERNET` is on it).
  - `checkReleaseNetworkLibraries` fails on a network-library module in the release runtime classpath, except Coil's
    OkHttp; Coil's `ImageLoader` refuses `http`/`https` data.
- **Local data only:** music via MediaStore, the library, playlists, presets and tag sync state in Room
  ([[module-core-database]]), settings in DataStore ([[module-core-datastore]]), artwork cached in app storage
  ([[per-track-artwork]]). No analytics, crash reporting, cloud services or online lookups; no Retrofit, OkHttp,
  Firebase or data-collecting SDKs.
- **Permissions:** `READ_MEDIA_AUDIO` (13+) or `READ_EXTERNAL_STORAGE` through the gate ([[module-core-permissions]]);
  `INTERNET` for LAN tag sync only; `ACCESS_NETWORK_STATE` (install-time), so automatic syncs run on Wi-Fi only;
  `POST_NOTIFICATIONS` (13+), asked after a pairing, for tag sync's file-update notification ([[module-app]]).
- **UI:** local-first. Tag sync shows only a "last synced" line and a pending file-updates banner; there are no network
  loading states elsewhere.
- **Consequence kept from the offline era:** no live audio visualiser, which would need `RECORD_AUDIO`
  ([[module-feature-equalizer]]).

## Related
[[claude-md]], [[module-core-sync]], [[custom-tags]], [[module-build-logic]], [[module-core-database]],
[[module-core-datastore]], [[per-track-artwork]], [[module-core-permissions]], [[module-app]],
[[module-feature-equalizer]]

## Disagreements & open questions
- The slug keeps the old "offline" name so existing links resolve; the title and first alias carry the current rule.
- `CLAUDE.md` § Technical Implications still says "No Retrofit/OkHttp" while the release check allows Coil's OkHttp
  as a transitive library. Both hold: no HTTP client is used for networking, and Coil cannot load `http`/`https`.
