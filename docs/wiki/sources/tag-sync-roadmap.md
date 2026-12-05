---
type: source
summary: "The tag sync roadmap: what the phone must do for LAN tag sync with the PC (R1–R14), four dependent phases A–D, ten cross-phase decisions and the phase gates."
aliases: ["2026-11-17-tag-sync-roadmap", "tag sync roadmap"]
tags: [source, tag-sync, plan]
sources: []
updated: 2026-12-05
---
# Tag sync — roadmap

The tag sync roadmap: what the phone must do for LAN tag sync with the PC (R1–R14), four dependent phases A–D, ten
cross-phase decisions and the phase gates.

Raw source: `docs/superpowers/plans/2026-11-17-tag-sync-roadmap.md`. NTK rollout step 3, the Rolla sync client
([[tag-sync]]). The spec is the NTK hub design (`../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 6,
approved 2026-11-15); the wire format is authoritative in YouTubePlaylistService's Tag Sync API note; the rule is
[[offline-privacy-architecture]]. Only phase A had a full plan at first; each later plan was written from the landed
code once the phase before it was accepted.

**Requirements (R1–R14, condensed):** `INTERNET` allowed, network code only towards the paired PC on a private
address, no HTTP library (R1); an exact release permission allowlist replaces `checkReleaseManifestNoInternet` (R2);
trust only the pinned SHA-256 certificate fingerprint, never CA validation (R3); UDP discovery, with a discovered
fingerprint confirmed by the owner (R4); pairing with a 6-digit code (R5); `POST /tags/sync` with `baseRevision`
(R6); silent apply plus `reserveIds` (R7); `fileOps` applied exactly once per file from a Room queue, MP3 and FLAC only
(R8); the "Update N tracks · Apply" banner and an optional notification (R9); "Sync with PC" and a "Last synced" line
(R10); automatic syncs that poll `GET /tags/revision` (R11); every status code mapped (R12); the app works fully
without the PC (R13); the anti-goals (R14).

**Phases:** A, the network foundation ([[tag-sync-phase-a-plan]]); B, pair and sync by hand
([[tag-sync-phase-b-plan]]); C, file updates ([[tag-sync-phase-c-plan]]); D, automatic sync and the walk
([[tag-sync-phase-d-plan]]). Each ends green on the JVM gate (`spotlessCheck detekt lint testDebugUnitTest
assembleRelease check`) with its vault updates; B, C and D end with a device walk by the user on the Motorola.

**Cross-phase decisions:**
1. One new module, [[module-core-sync]], with the network code, pairing store, engine and worker; the UI lives in
   [[module-feature-tageditor]]'s `managetags` package, next to the file writes.
2. `java.net` / `javax.net` imports only under `core/sync/src/`; `checkNoNetwork` keeps its forbidden list everywhere.
3. The release manifest check becomes an exact allowlist (`checkReleaseManifestPermissions`).
4. Private or loopback peers only, the same ranges YPS serves; a typed address resolving elsewhere is refused before
   connecting.
5. The pairing (host, port, fingerprint, clientId, token, device name) is one JSON file in `noBackupFilesDir`; no
   Keystore wrapping.
6. A moved PC is found again by discovery and accepted silently only if its fingerprint equals the pinned one.
7. Compare-and-swap apply: the answer is applied only if the lists still equal what was sent, in one Room
   transaction; otherwise the sync reruns from the old base.
8. File updates are stored as a per-song diff (`removed`, `added`), composed across batches; Apply writes
   `(inFile − removed) ∪ added` from a fresh copy.
9. Silent apply goes through `applyImport`, so every custom tags phase 3 editor guarantee holds.
10. Formats Rolla cannot write (M4A, WAV, OGG) get no file update; the status says how many were skipped.

**Rules for every phase:** commits are user-triggered; device steps on the Motorola only; never write a token, a
fingerprint or the PC's address into the vault or a commit; the hub (`../docs/`) is changed only by the hub
controller.

**Phase gates:** A → B, the client types match the spec and a JVM test pairs and syncs against an in-process HTTPS
server; B → C, the queue rows are what Apply needs and every editor keeps its guarantees after a silent apply; C → D,
Apply is idempotent per batch and never writes without consent.

## Mentions
[[tag-sync]], [[custom-tags]], [[offline-privacy-architecture]], [[module-core-sync]], [[module-core-database]],
[[module-core-data]], [[module-feature-tageditor]], [[module-core-tagio]], [[module-core-model]], [[module-app]],
[[module-build-logic]], [[multi-module-architecture]], [[development-history]]

## Related
[[tag-sync-phase-a-plan]], [[tag-sync-phase-b-plan]], [[tag-sync-phase-c-plan]], [[tag-sync-phase-d-plan]],
[[custom-tags-roadmap]]

## Disagreements & open questions
- Decision 1 says `:core:sync` depends on `:core:data`, `:core:database`, `:core:model` and `:core:tagio`. The code
  depends on `:core:model` and `:core:data` only (`core/sync/build.gradle.kts`; `:core:testing` for tests). Code wins
  ([[module-core-sync]]).
- Phase B's row names the Room tables `sync_state` and `sync_file_update`; [[tag-sync-phase-b-plan]] and the code use
  `tag_sync_state` and `sync_file_updates` ([[module-core-database]]).
- R11 says every automatic check polls `GET /tags/revision`; [[tag-sync-phase-d-plan]]'s design call 1 skips the poll
  when a sync is needed anyway. A recorded deviation that changes no outcome.
- Phase D's plan file is named `2026-11-26-tag-sync-phaseD-automatic-sync.md`, not `…-phaseD-automatic.md` as the
  table guessed.
