---
type: ledger
status: history
date: 2026-11-27
plan: "docs/superpowers/plans/2026-11-26-tag-sync-phaseD-automatic-sync.md"
rulings: 16
deferred_minors: 20
tags: [ledger, rulings, custom-tags, sync]
related: ["[[Custom tags]]", "[[core-sync]]", "[[core-data]]", "[[core-database]]", "[[Ledgers]]", "[[2026-11-26-tag-sync-phaseD-automatic-sync]]", "[[2026-11-17-tag-sync-roadmap]]"]
---

# Ledger rulings — Tag sync phase D (automatic sync)

Every ruling and deferred minor from the execution ledger (`.superpowers/sdd/2026-11-26-tag-sync-phaseD-automatic-sync/`,
git-ignored), each with what it costs if wrong. The run went from 2026-11-26 to 2026-11-27. Nothing was committed: the
user commits after phases C and D are both complete. Spec: hub design § 6.2, roadmap R11 and the user's ruling
"automatic syncs on Wi-Fi only" (2026-11-26); the user opted out of further design questions.

## Rulings
1. **No commits during the run; reviews diff tree snapshots; every subagent on Opus; the controller writes the vault**
   — repo rules — cost: none.
2. **Task 0 (device probe) waits for the phone; Tasks 1–4 (JVM) go ahead** — cost: a design change after Task 4 if
   the probe had shown something unforeseen. It showed nothing (bucket ACTIVE, background allowed).
3. **Execution went ahead with subagent-driven development** after the user's "proceed with development", before they
   read the plan — cost: rework of any design call the user rejects.
4. **The app manifest's `tools:node="remove"` on `ACCESS_NETWORK_STATE` is removed, so the permission ships** — the
   Wi-Fi check and WorkManager's unmetered constraint both need it — cost: Media3 and Glance also hold a normal,
   install-time permission they don't use. Plan defect: it said "WorkManager merges it" without checking the manifest.
5. **The widget gets a device check after WorkManager 2.7.1 → 2.10.1** — cost: a late widget regression. It passed.
6. **The worker also checks `isOnWifi`** (Task 4 I1): the user's "Wi-Fi only" binds over the plan's UNMETERED-only
   worker, which Ethernet or unmetered cellular would pass — cost: none (Wi-Fi is a subset).
7. **The worker's check is wrapped so it always returns `Result.success()`** (Task 4 M1 re-graded Important: it
   breached a stated constraint) — cost: none.
8. **`@Suppress("ReturnCount")` in `syncIfNeeded` accepted** (precedent `FolderPaths.kt`) — cost: none.
9. **The status line's compare-and-set compares outcomes by `equals`**, so an equal newer failure is cleared by an
   up-to-date poll — the poll itself reached the PC — cost: "Last synced" shows one check early.
10. **The final whole-branch review ran before the device gate** (the phone was away) — cost: a second,
    device-driven fix after it. It happened: walk fix W1.
11. **One final fix wave for Minors 1 (`api.revision` into `guarded`), 2 (KDoc), 3 (a throw from
    `schedule()`/`cancel()` ended the pairing collector), 6 (a 122-character comment)** — cost: one extra review round.
12. **The worker's Wi-Fi gate reads `activeNetwork`, not `WorkerParameters.network`** (final Minor 5): the gate asks
    "is the phone on Wi-Fi now" — cost: on a dual-network phone, a run on a non-Wi-Fi network while Wi-Fi is up;
    harmless.
13. **Foreign Wi-Fi traffic (final Minor 4) goes to [[Known Issues]]**, a consequence of "any Wi-Fi" — cost: polls,
    sync attempts and a UDP broadcast on other Wi-Fi networks, with nothing readable sent.
14. **Walk finding W1 fixed in code:** a list-change request is sent only when `hasUnsyncedListChanges()` is true when
    the debounce fires (a throw counts as true). Before it, a sync's own apply triggered a poll 5 s later; after a
    background run that poll hit Android 16's network block on the cached process and left "PC not reachable" — cost:
    none seen; device-verified 2026-11-27.
15. **Walk finding W2 (R8-short class names in failure logs) goes to [[Known Issues]], no code change** — names map
    back through `mapping.txt` — cost: harder log reading.
16. **W1's three review Minors are deferred** — not defects in shipped behaviour — cost: a later refactor could gate
    app-start checks on the compare unnoticed.

## Deferred minors
- Task 1: no exact-format hash test; the copied `database` parameter-name warning; no non-null `listsHash` round trip
  in real Room.
- Task 2: compare-and-set by `equals` (ruling 9); three failure cases in one test; no poll test for `Unauthorized` or
  `RateLimited`.
- Task 3: a paired-flow failure is uncaught (`load` never throws); the lists loop is dead after one failure; a foreign
  `CancellationException` stops the consumer (unreachable today); no guard against a second `start()`; a request
  before `start()` is untested; no Ethernet test; member order. (Task 3's "one extra poll after each list-changing
  sync" is gone with W1.)
- Task 4: a stray comment in the merged manifest; `runPeriodicCheck` duplicates `runCheck` but for the log prefix;
  `offWifi_runsNoCheck` does not assert an empty log.
- Final: the worker reads `activeNetwork` (ruling 12).
- W1: no test pins app-start requests ignoring the compare; none pins the compare running at debounce time; the test
  class KDoc (line 23) still says a list change requests a check.

## Device gate (Motorola, Android 16)
Room suite 154/154 (8→9 migration included); `tag-sync-check` in `dumpsys jobscheduler` with NOT_METERED; widget
unchanged on WorkManager 2.10.1; the owner's walk with the real PC, steps 1–6, passed ([[core-sync]]). Step 7
(re-pair to see the notification ask) is optional and was left to the owner.
