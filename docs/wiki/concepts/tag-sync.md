---
type: concept
summary: "Tag sync: the phone's custom tag lists sync with YouTubePlaylistService on the user's PC over pinned HTTPS on the home network, with a safe apply, per-song file updates applied with consent, and automatic syncs on Wi-Fi."
aliases: ["tag sync", "Tag sync with the PC", "LAN tag sync", "Sync with PC"]
tags: [concept, tag-sync, network, custom-tags]
sources: ["[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-a-plan]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/tag-sync-phase-d-plan]]", "[[sources/claude-md]]"]
updated: 2026-12-05
---
# Tag sync

Tag sync: the phone's custom tag lists sync with YouTubePlaylistService on the user's PC over pinned HTTPS on the home
network, with a safe apply, per-song file updates applied with consent, and automatic syncs on Wi-Fi.

The only network feature of Rolla Music ([[offline-privacy-architecture]]). The [[custom-tags]] lists (tags and
subtags, with their IDs) are mastered by YouTubePlaylistService (YPS), which tags its downloads with the same IDs.
Built in four phases on `feat/tag-sync` ([[tag-sync-roadmap]], [[development-history]]); the code is
[[module-core-sync]], with the state in [[module-core-database]] and [[module-core-data]] and the UI in
[[module-feature-tageditor]].

## Pairing and trust
- The phone finds the PC with a UDP broadcast (`NTK-YPS-DISCOVER 1`, port 47321) or takes a typed address, and talks
  only to private or loopback addresses ([[tag-sync-phase-a-plan]]).
- It trusts only the certificate whose SHA-256 the owner compared on both screens at pairing (16 groups of 4 hex
  characters); never a CA. A PC that changed address is found again only under the same fingerprint.
- The pairing (host, port, fingerprint, client ID, token, device name) is one file in `noBackupFilesDir`, so a
  backup restored on another phone cannot impersonate this one. Tokens, codes, hosts and fingerprints are never
  logged.

## One sync
- Export the lists, `POST /tags/sync` with the last revision as the base, then apply the merged answer silently, like
  an import, in one Room transaction, and only if the lists are still exactly what was sent. A change made meanwhile
  discards the answer and the sync reruns from the same base, at most three times ([[tag-sync-phase-b-plan]]).
- One sync runs at a time; pairing, unpairing, a paired import and Apply's writes take the same lock
  (`runExclusive`).
- **Anti-goals:** a tag created on the phone never disappears because a sync replaced the list; a tag the user removed
  never comes back; no frame other than `ROLLA_TAGS` changes.

## File updates
- When the PC renumbers or deletes an ID, its answer carries `fileOps` (`remap`, `strip`). The phone stores them as a
  per-song diff (`removed`, `added`), composed across batches, in a queue that survives restarts.
- The Manage tags banner "Update N tracks for synced tag changes · Apply" asks for one batched write consent, then
  writes `(inFile − removed) ∪ (added ∩ known)` from a fresh copy of each file: idempotent, never re-adding a deleted
  tag, never touching IDs the diff does not name ([[tag-sync-phase-c-plan]]). M4A, WAV and OGG are counted as "can't be
  updated". A queue row is removed only if unchanged since Apply read it.
- A notification says the same when a sync queued songs outside Manage tags, if notifications are allowed; the app
  asks for that permission once, after a pairing ([[module-app]]).

## Automatic syncs
- At app start and resume, 5 s after the last list change, and every 15 minutes through WorkManager while paired
  ([[tag-sync-phase-d-plan]]). All automatic syncs run on Wi-Fi only (the user's ruling, 2026-11-26); "Sync with PC"
  by hand works on any network.
- Each check is `syncIfNeeded()`: it syncs at once when there is no sync state or the lists changed since the last sync
  (a SHA-256 of the lists in Room v9), otherwise it asks for the revision and syncs only if it moved.
- Automatic syncs are silent; failures show only in the Manage tags status line ("PC not reachable", …).

## Related
[[custom-tags]], [[offline-privacy-architecture]], [[module-core-sync]], [[module-core-database]], [[module-core-data]],
[[module-feature-tageditor]], [[module-app]], [[tag-sync-roadmap]], [[tag-sync-phase-a-plan]],
[[tag-sync-phase-b-plan]], [[tag-sync-phase-c-plan]], [[tag-sync-phase-d-plan]], [[development-history]]
Vault: [[core-sync]], [[Custom tags]], [[Network is allowed for LAN tag sync only]], [[A tag deleted on the phone is stripped from its files at once]], [[The app asks for notification permission after pairing]]

## Disagreements & open questions
- The phase C plan says the app never asks for `POST_NOTIFICATIONS`; the later ADR "The app asks for notification
  permission after pairing" and the code (`MainActivity`) ask once after a pairing. Code wins
  ([[tag-sync-phase-c-plan]]).
- A re-pairing's first sync is a union from base 0, so tags deleted on the phone since the last sync can come back;
  the Unpair dialog says so (phase C, Task 5).
- On a phone in a restricted standby bucket the 15-minute worker may rarely run; the foreground triggers still work
  (phase D, Task 0).
