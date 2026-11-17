---
type: ledger
status: history
date: 2026-11-17
plan: "docs/superpowers/plans/2026-11-17-tag-sync-phaseA-network.md"
rulings: 12
deferred_minors: 8
tags: [ledger, rulings, custom-tags, sync]
related: ["[[Custom tags]]", "[[core-sync]]", "[[Ledgers]]", "[[2026-11-17-tag-sync-phaseA-network]]", "[[2026-11-17-tag-sync-roadmap]]"]
---

# Ledger rulings — Tag sync phase A (network foundation)

Every ruling and deferred minor from the execution ledger (`.superpowers/sdd/2026-11-17-tag-sync-phaseA-network/`,
git-ignored), each with what it costs if wrong.

## Rulings
1. **No commits; reviews diff git tree snapshots** — [[Commits are user-triggered]]; the skill's review packages need
   commits — cost if wrong: none (same diff content).
2. **Implementers never stage**; the 28 unrelated uncommitted vault edits from the hub restructure stay out of this
   phase's commit — cost: one manual staging pass.
3. **Every subagent on Opus** ([[Subagents run on Opus]]).
4. **Task 0's device run deferred** until the phone was connected; it then ran and passed (HTTPS 401 with the pinned
   fingerprint; UDP unicast and broadcast answered) — cost if it had failed: phase B replanned, phase A code kept.
5. **`PinnedHttps` is `@Provides`d** with real resolver, opener and 3 s / 10 s timeouts (Hilt cannot inject function
   types) — cost: none.
6. **Implementers run spotless, detekt and the module tests** before reporting — cost: none.
7. **The plan's sample address was the real PC address** (a breach of its own rule): replaced by `192.168.1.20` in the
   plan and the brief — cost: none.
8. **Lenient fingerprint parse in discovery kept** (uppercase or colon forms normalise to the same hash) — cost: none.
9. **Counters accept 0..`MAX_CUSTOM_TAG_ID`** (IDs stay 1..MAX): YPS sends 0 for a kind it never issued — cost: none.
10. **Device name checked 1..64 before trimming** (stricter than YPS for padded names) — cost: such a name is refused
    locally; phase B uses `Build.MODEL`.
11. **Task 4 rulings:** dedup on the whole reply (a spoofed reply from the PC's address cannot hide the genuine one);
    send failures propagate as `IOException`; cancellation closes the socket. The implementer corrected the
    controller's `invokeOnCompletion` suggestion to a child `Job` (the suggestion would never have fired) — cost: none.
12. **Task 5 and the final fix wave:** the controller writes the vault (repo rule); one fixer for the final review's
    code items; the wiki is re-ingested later, never hand-edited — cost: none.

## Deferred minors and carried items
- T0 M1/M3: the probe aborts before its log line if a broadcast send throws; a debug line per timeout (probe only).
- T1 M2–M4: the import-only scan's gaps; a nameless permission element prints `[]`; a configuration-cache capture
  (the cache is off).
- T2 M1/M3: IPv4-mapped IPv6 untested (fails safe); a tautological exception test.
- T3 M3: the Hilt module's timeout test checks constants only; M5: no overall deadline on a cancelled exchange
  (phase B).
- T4 R1: a cancellation assertion that cannot fail (the timing assertion is the real check).
- T5 n3: whether the client or the test server broke under Conscrypt is unknown; the phase B device walk runs a pinned
  sync through the phone's Conscrypt client and a wrong-fingerprint case.
- Final review m4: host names reach the system resolver before the private-address check (Private DNS); phase B stores
  the discovered literal.
- `SyncPairingStoreDeviceTest` ran on the Motorola 2026-11-18: 2 tests, 0 failures (save twice loads exactly the
  second; a corrupt file loads as null).
