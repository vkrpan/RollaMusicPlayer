---
type: ledger
status: history
date: 2026-11-18
plan: "docs/superpowers/plans/2026-11-18-tag-sync-phaseB-pair-and-sync.md"
rulings: 16
deferred_minors: 9
tags: [ledger, rulings, custom-tags, sync]
related: ["[[Custom tags]]", "[[core-sync]]", "[[Ledgers]]", "[[2026-11-18-tag-sync-phaseB-pair-and-sync]]", "[[2026-11-17-tag-sync-roadmap]]"]
---

# Ledger rulings — Tag sync phase B (pair and sync by hand)

Every ruling and deferred minor from the execution ledger (`.superpowers/sdd/2026-11-18-tag-sync-phaseB-pair-and-sync/`,
git-ignored), each with what it costs if wrong.

## Rulings
1. **No commits during the run; reviews diff tree snapshots; every subagent on Opus** — repo rules — cost: none.
2. **The engine's `lastOutcome` belongs to Task 4** (the plan called it a later amendment) — cost: none.
3. **Single flight:** a `syncNow` during a running sync joins it (Review Focus 5 over the plan's "waits") — cost: none.
4. **Planner input contract:** every pending song must be in `links` (`EMPTY` when it has none); diffs stay relative to
   the current links. The controller's own first expectation (keep a pending removal outside the links) was wrong and
   reverted: it would make phase C rewrite files for nothing — cost: none.
5. **Planning moves inside `applySync`'s transaction** (links read in the transaction): reading them outside could queue
   a stale add that brings back a tag removed outside the app (anti-goal) — cost: none.
6. **A damaged pending row makes every sync roll back** (by design); the engine maps the exception to `Rejected` —
   cost: syncs blocked until phase C's recovery path.
7. **Task 2 code proceeded without the phone**; its device run became a gate before the final review (passed: 145/145,
   a removed `@Transaction` caught) — cost: none.
8. **Two Room device tests that cannot fail on Android 16 are kept and recorded** (chunking under 32 766 variables; a
   selection the planner masks) — cost: weak test pair.
9. **Only the merged lists are validated** against the naming rules (a later rule change must not fail every sync) —
   cost: none.
10. **Task 4 deviations accepted:** `PairingStore` interface, `@SyncScope`/`@SyncClock`, a rediscovered host saved
    only after a successful retry, `RefusedAddress` also rediscovers, rediscovery on the paired port — cost: none.
11. **`discoverAt` lives in `:core:sync`** (`:feature` cannot import `java.net`) — cost: none.
12. **New kit pieces:** `Typography.fingerprint` (monospace) and `OneUiMenuItem(loading, loadingDescription)` — the kit
    stays the single component source — cost: none.
13. **Back during an in-flight pairing closes the step only;** the pairing finishes and its result is delivered —
    cost: none.
14. **Copy:** "Not synced yet" for paired-but-never-synced; the unpair confirm is not destructive (tags stay); ⋮ order
    Export, Import, then the sync items — cost: copy change.
15. **Final review I1, option (a):** an Import while paired clears the sync state, so the next sync is a union and never
    deletes on the PC (the non-destructive default; the owner may choose option b, a warning instead) — cost: an import
    no longer deletes on the PC.
16. **Final fix deviations accepted:** the phone-side "merged holds every sent ID" check exempts IDs a strip/remap of the
    same kind accounts for; discovery spacing 1 200 ms app-wide — cost: none.

## Deferred and carried
- **Before phase D:** an Import confirmed while a sync runs can still be retried from the old base and delete on the PC
  ([[Known Issues]]).
- **Phase C:** Apply reads each file fresh; Apply never adds an ID absent from the current list; a recovery path for a
  damaged pending row; a silent `clearSyncState` failure after an import.
- **Design limitation:** Unpair and pair again → the first sync is a union, so a tag deleted on the phone since its last
  sync comes back ([[Known Issues]]).
- **Cross-system (hub):** YPS `--pairing-code` prints the fingerprint ungrouped; the sync request carries no client
  counters.
- Parked minors: an `exportLists` test duplicating coverage; `getAllByName` for typed names (Task 5 M1); Task 4 minors
  3–9 (polish).
