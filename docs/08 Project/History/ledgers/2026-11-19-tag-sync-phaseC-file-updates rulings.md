---
type: ledger
status: history
date: 2026-11-26
plan: "docs/superpowers/plans/2026-11-19-tag-sync-phaseC-file-updates.md"
rulings: 24
deferred_minors: 17
tags: [ledger, rulings, custom-tags, sync]
related: ["[[Custom tags]]", "[[core-sync]]", "[[core-database]]", "[[feature-tageditor]]", "[[Ledgers]]", "[[2026-11-19-tag-sync-phaseC-file-updates]]", "[[2026-11-17-tag-sync-roadmap]]"]
---

# Ledger rulings — Tag sync phase C (file updates)

Every ruling and deferred minor from the execution ledger (`.superpowers/sdd/2026-11-19-tag-sync-phaseC-file-updates/`,
git-ignored), each with what it costs if wrong. The run went from 2026-11-19 to 2026-11-26. Nothing was committed: the
user commits after phases C and D are both complete.

## Rulings
1. **No commits during the run; reviews diff tree snapshots; every subagent on Opus; the controller writes the vault**
   — repo rules — cost: none.
2. **Task 7 (YPS KI-29) runs in the YPS repo as its own unit**; it commits only when the user asks — cost: none. The
   user committed, deployed and pushed it (YPS `6f37136`).
3. **Device steps wait for the phone; JVM work proceeds** — cost: none.
4. **The ViewModel builds its own `SongTagRewriter`** (constructor unchanged for the existing tests); two existing
   delete clean-ups are kept — cost: none.
5. **`applySync` returns `Int?`** (null = the lists changed, else the rows queued) — cost: none.
6. **First `Log` use in `:core:database`**, a rule-only message — cost: none.
7. **A dropped damaged row is warned, not counted** (Review Focus 5's "counted" had no consumer) — cost: none.
8. **`FileUpdateQueue` no longer re-upserts unchanged rows** (`queuedSongs` = the upserts) — cost: none.
9. **Apply's message: none on full success**, as the delete — cost: none.
10. **Banner drawn as text plus an "Apply" text button**; the consent covers M4A/WAV/OGG songs too (the format is known
    only from the copy; they are never written); the banner hides while busy — cost: none.
11. **Links updated in the same transaction as the row's compare-and-swap, each song's write under
    `TagSyncEngine.runExclusive`, the banner hidden and Apply ignored while syncing** (Task 4 review Important: a sync
    during or right after Apply planned from links that lagged the written file, so a PC strip of a just-written tag
    was cancelled out). It moved `runExclusive` forward from Task 5 — cost if wrong: a fix round.
12. **An extra `isFileUpdatePending` check inside `runExclusive`** (write only if the row is still the one Apply read),
    defensive for phase D's background syncs — cost: one read per file.
13. **`completeFileUpdate(update, fileIds: CustomTagIds?)`**: null (a format that can't take the field, or an orphan)
    leaves the links — cost: none.
14. **Task 7 ran in parallel with Task 4's fix round**: different repository, no shared files — cost: a re-run.
15. **Unpair confirm split into the title "Unpair from the PC?" and a body**, as phase B shipped — cost: none.
16. **Task 6's concerns are observations, not blockers**: the no-op on Android 13+ is the brief's Step 0 outcome;
    pairing's first sync may post while Pair with PC covers Manage tags; a tap rebuilds the task (an unsaved open
    editor is lost, as any `NEW_TASK` deep link); the manifest filter is checked only on the device; the notification
    was not cancelled (fixed later, M3) — cost: a fix round.
17. **The final whole-branch review ran before the device gate and the walk**, so both test the final code once —
    cost: one more fix round after a device failure.
18. **One fix wave: I2, M1, M2, M3, M7, M8, R4.** M2: the notification's N is the queue's total pending count after the
    sync, posted only when the sync queued songs, so the banner and the notification agree — cost: a one-line change.
19. **Deferred from the final review:** R2 (Apply overwrites a non-JSON `ROLLA_TAGS`; [[Known Issues]] widened), M6
    (unguarded library read; [[Known Issues]]), Task 6 Minor 3 (pairing's post), M5 (the untracked
    `docs/design/calibration/` PNGs are not phase C work: stage by name at commit) — cost: the owner's decisions.
20. **The controller added the `created_at` compare-and-swap device test** the final review specified (test-only) —
    cost: a test the re-review never saw; its device run and mutation are the evidence.
21. **The controller fixed one device test's expected order**: `observeSongCustomTagIds` orders by `kind` stored as
    text, so SUBTAG comes before TAG; product code right — cost: none.
22. **The walk's YPS sync 1 sent empty lists** instead of "the current master lists": a base-0 sync is all creates, so
    it changes nothing and its answer is the master lists — cost: none seen (14 → 13 tags, subtags unchanged).
23. **The optional second-tag delete-then-apply by hand was skipped**; the tests cover it (`applyTo`'s `added ∩ known`)
    — cost: one by-hand check.
24. **Task 6 stays in phase C** (ponytail ultra suggested deferring it; the user switched back to full) — cost: none.

## Deferred minors
1. Task 1 Minor 1: the stale-recovery guard has no test (`isBusy` keeps delete and Apply apart).
2. Task 1 Minors 3–4: harmless.
3. Task 1 Minor 5: an uncopyable file stays pending for ever — [[Known Issues]].
4. Task 2 Minors 2–4: log before commit, a rollback test, the no-ops answer.
5. Task 2 Minor 5: `PendingFileUpdate`'s `toString` prints its token; nothing logs it. Never log the object.
6. Task 2 Minor 6: rows decoded twice.
7. Task 3 Minor 2: share the planner's operators.
8. Task 4 M3: no ViewModel-level Apply cancellation test (Apply is idempotent; the screen can't be left while busy).
9. Task 4 M4 = R2: [[Known Issues]].
10. Task 5 Minor 2: the paired import waits with no progress line (phase D polish).
11. Task 6 Minor 3: pairing's first sync notifies (API ≤ 32 only).
12. Task 6 Minor 5: a tap clears the task (known behaviour).
13. Task 6 Minor 7: the notifier's `@Inject` wiring is untested on API ≤ 32.
14. Final review M6: unguarded library read — [[Known Issues]].
15. Task 7: an optional Troubleshooting note on pairing; `autocrlf` warning noise (YPS).
16. Final fix wave concern: a failed queue-count read posts nothing (logged by class name; the banner still shows).
17. Phase B carry: a cancelled HTTPS exchange is not interrupted (no overall deadline) — [[Backlog]].

## Evidence
- JVM: `:core:sync` 260, `:core:data` 242, `:feature:tageditor` 320, `:app` 92, `:core:model` 55; detekt, Spotless and
  `checkReleaseManifestPermissions` green; every task's tests mutation-checked with sha256 restores.
- Device (Motorola, Android 16): `:core:database` 153/153; comparing only `song_id` in `completeFileUpdate` turns two
  compare-and-swap tests RED.
- Walk (2026-11-26): a throwaway tag ticked on one track and synced; deleted in YPS as the local AFE client (revision
  15 → 16); the phone's sync showed the banner, Apply with consent removed the tag from the file and the chips. No
  notification on Android 16 (no `POST_NOTIFICATIONS`); `rollamusic://managetags` from Home opens Manage tags.
