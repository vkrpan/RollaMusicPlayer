# Tag sync with the PC: roadmap

> Roadmap for NTK rollout step 3 (the Rolla sync client). Only phase A has a full plan
> ([[2026-11-17-tag-sync-phaseA-network]]). Each later plan is written after the phase before it is accepted, from the
> landed code and this roadmap's "Produces" blocks.

**Spec:** the NTK hub design `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` § 6 (approved by the user
2026-11-15). The wire format is authoritative in YPS `YouTubePlaylistService Docs/04 API/Endpoints/Tag Sync API.md`
(deployed 2026-11-17); the client obligations are in the hub contract `docs/04 Integration/Contracts/NTK Tag Sync API.md`
§ Writer obligations and § Consumers. Rule: [[Privacy first, LAN sync only]]; decision:
[[Network is allowed for LAN tag sync only]].

**Server state (2026-11-17):** YPS listens on `https://<pc>:47321/api/v1` and answers UDP discovery on 47321; the PC's
network is Private; `--pairing-code` prints a 6-digit code, the port, the certificate fingerprint and the PC's
addresses. The registry is seeded. Nothing has paired yet.

## What the phone must do (from the spec and the contract)

| # | Requirement | Source | Phase |
|---|---|---|---|
| R1 | `INTERNET` allowed; network code talks only to the paired PC on a private address; no HTTP library (`HttpsURLConnection`) | spec § 6.1, rule | A |
| R2 | `checkReleaseManifestNoInternet` replaced by a check that allows `INTERNET` and still fails on unexpected permissions and network SDKs | spec § 6.1, § 12 | A |
| R3 | Trust only the certificate whose SHA-256 (DER, lowercase hex) equals the pinned fingerprint; never CA validation | API note § Pairing, contract | A |
| R4 | UDP discovery: send `NTK-YPS-DISCOVER 1` to port 47321; reply `{"service":"yps-tags","version":1,"port","fingerprint"}`; a discovered fingerprint is shown and confirmed by the owner, never trusted alone | API note § UDP discovery, contract | A (protocol), B (UI) |
| R5 | Pairing: Manage tags ⋮ → "Pair with PC": discovery or a typed address, the 6-digit code, the fingerprint shown; `POST /pairing/complete {code, deviceName, kind:"rolla"}` → `{clientId, token}`; the token is shown once by the server and stored by the phone | spec § 5.2, § 6.3, API note | A (client), B (screen) |
| R6 | `POST /tags/sync {clientId, baseRevision, tags[], subTags[]}` → `{revision, tags, subTags, counters{tag,subTag}, fileOps[]}`; first sync uses `baseRevision` 0 | API note § Endpoints | A (client), B (engine) |
| R7 | Silent apply: replace the lists through the import path without the clash dialog, then `reserveIds` with `counters` | spec § 6.2 | B |
| R8 | `fileOps` (`remap from→to`, `strip from`, per kind) applied **exactly once per file** from a pending queue in Room that survives restarts; MP3 and FLAC only | spec § 6.3, contract | B (queue), C (apply) |
| R9 | Banner on Manage tags: "Update 14 tracks for synced tag changes · Apply"; Apply runs the batched consent and write path; declining keeps them pending; a notification only if notification permission is already granted | spec § 6.3 | C |
| R10 | "Sync with PC" in Manage tags ⋮ and a "Last synced 14:32 · 2 new tags" line; "PC not reachable" when it is | spec § 6.2 | B |
| R11 | Automatic sync at app start and resume, after a local tag change (debounced), every 15 minutes via WorkManager on unmetered Wi-Fi; each check polls `GET /tags/revision` and syncs only when the revision moved or local changes are pending | spec § 6.2 | D |
| R12 | Status codes: 400, 401, 403, 409 `registry not seeded`, 410, 413, 415, 429 `Retry-After`, 500; error bodies `{"error": "..."}` | API note § Status codes | A (mapping), B (UI) |
| R13 | The app works fully without the PC; sync never blocks a screen | rule | all |
| R14 | Anti-goals: a tag created on the phone never disappears because a sync replaced the list; a tag the user removed never comes back; no frame other than `ROLLA_TAGS` changes | spec § 3 | B, C |

## Phases

| Phase | Builds | Plan file | Depends on |
|---|---|---|---|
| **A. Network foundation** | `:core:sync` module; build checks (R1, R2); pinned HTTPS (R3); API client and status mapping (R6, R12, pairing call of R5); discovery client (R4); pairing store | `2026-11-17-tag-sync-phaseA-network.md` | none |
| **B. Pair and sync by hand** | Room v8 (`sync_state`, `sync_file_update`); the sync engine (compare-and-swap apply, `reserveIds`, file-update queue); the pairing screen; Manage tags ⋮ "Pair with PC", "Sync with PC", "Unpair"; the status line; Privacy screen copy | `…-tag-sync-phaseB-pair-and-sync.md` (later) | A |
| **C. File updates** | The shared song-rewrite run (extracted from Manage tags' delete loop); the banner and Apply; the notification | `…-tag-sync-phaseC-file-updates.md` (later) | B |
| **D. Automatic sync and the walk** | Start/resume trigger, debounced local-change trigger, WorkManager periodic sync; manifest allowlist update for WorkManager; the owner walk with YPS (YPS plan Task 8 steps 5 to 7) | `…-tag-sync-phaseD-automatic.md` (later) | C |

Each phase ends green on the JVM gate (`./gradlew spotlessCheck detekt lint testDebugUnitTest assembleRelease check`)
and with its vault updates; B, C and D each end with a device walk on the Motorola by the user.

## Cross-phase decisions (Claude's calls, for the user to check)

1. **One new module, `:core:sync`.** It holds the network code, the pairing store, the sync engine and (phase D) the
   worker. It depends on `:core:data`, `:core:database`, `:core:model` and `:core:tagio`; no feature depends on another.
   The UI (pairing screen, banner, status line) lives in `:feature:tageditor`'s `managetags` package next to Manage
   tags, because the file writes and `MediaWriteRequester` already live there.
2. **`java.net` and `javax.net` imports are allowed only under `core/sync/src/`** (main, test, androidTest). `checkNoNetwork` keeps its
   forbidden list (`retrofit2`, `okhttp3`, `com.google.firebase`, `io.ktor.client`) everywhere, and `java.net.` /
   `javax.net.` everywhere else.
3. **The release manifest check becomes an exact permission allowlist** (`checkReleaseManifestPermissions`): any
   permission not on the list fails the build. Phase A adds `android.permission.INTERNET`; phase D adds what WorkManager
   merges (`ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, …), each named in that plan.
4. **The phone talks only to private or loopback addresses**, the same ranges YPS serves (IPv4 10/8, 172.16/12,
   192.168/16, 169.254/16; IPv6 `::1`, `fe80::/10`, `fc00::/7`). A typed address that resolves elsewhere is refused
   before any connection.
5. **The pairing (host, port, fingerprint, clientId, token, device name) is stored in one JSON file in
   `noBackupFilesDir`.** The app sandbox protects it; Android backup never copies it, so a restored backup on another
   phone cannot impersonate this one. No Keystore wrapping (YAGNI for a token that only edits tag lists on the LAN).
6. **Address changes:** when the stored host stops answering, discovery runs and a reply is accepted silently only if
   its fingerprint equals the pinned one; the new host is saved. Anything else needs a new pairing.
7. **Compare-and-swap apply (anti-goal R14).** The engine exports the lists, syncs, then applies the answer only if the
   lists are still exactly what it sent, in one Room transaction that also stores the new revision, the "last synced"
   lists and the file updates. If a local change happened meanwhile, the answer is discarded and the sync runs again
   from the old base (YPS keeps that snapshot; a lost answer is harmless by contract).
8. **File updates are stored as a per-song diff, not as ops.** When an answer arrives, for each song whose links carry
   a `from` ID: `before` = the song's IDs (Room links, with any pending diff for that song applied), `after` = the ops
   applied in order to `before` (`remap`: replace `from` with `to` if present; `strip`: remove `from`). The row stores
   `removed = before − after` and `added = after − before`, upserted per song (a later batch composes onto the pending
   diff). Apply writes `(inFile − removed) ∪ added` from a fresh copy of the file, the editor's own rule, so a tag the
   user added or removed on that song in the meantime is kept (unless it is one of the IDs the diff itself names), and
   each batch reaches each file exactly once.
9. **Silent apply uses `applyImport`**, so every editor guarantee from custom tags phase 3 holds (ticks pruned to known
   IDs, never on the error fallback; `reserveIds` at load; save-time diff from a fresh copy). An apply while an editor
   is open is the same case as an import from inside an editor, which the user walked on 2026-11-12.
10. **Songs in formats Rolla cannot write** (M4A, WAV, OGG) get no file-update row; the status line says how many were
    skipped ("2 tracks can't be updated").

## Rules for every phase
- [[Spec wins over plan]], [[Commits are user-triggered]] (a "Commit" step means: stage and report ready to commit),
  [[Subagents run on Opus]], [[Device safety]] and [[Device tests run on the Motorola]] (`-s ZY22MBNVB4`),
  [[Song in code, Tracks on screen]], [[UI copy and spelling]] (British spelling, "Tracks"), [[No decorative toggles]],
  [[Build UI from tokens and the kit]], [[Module dependency direction]].
- Never write a token, a fingerprint copied from the device, or the PC's address into the vault or a commit message.
- Each phase updates [[Custom tags]] (Progress), [[Backlog]], the `:core:sync` module note (new in phase A) and the
  rule [[Privacy first, LAN sync only]] when its "How to apply" changes. The hub (`../docs/`) is changed only by the
  hub controller: report cross-system impact at the end of each phase.

## Phase gates (the next plan checks these before it is written)
- **A → B:** `YpsSyncApi`, `PinnedHttps`, `YpsDiscovery` and `SyncPairingStore` match R4 to R6 and R12 as the spec
  needs them (not as phase B's plan would like them); a JVM test pairs and syncs against the in-process HTTPS server.
- **B → C:** the pending-diff table's rows are exactly what C's Apply needs; every screen that holds tag state across a
  navigation to Manage tags (single and batch editors, Find tracks) still meets its phase 3/4 guarantees after a silent
  apply.
- **C → D:** Apply is idempotent per batch (a second Apply after a crash writes nothing new); no path writes a file
  without the user's consent.
