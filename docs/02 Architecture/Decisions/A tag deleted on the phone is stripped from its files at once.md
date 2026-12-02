---
type: decision
adr: "ADR-030"
status: active
date: 2026-12-02
source: "user, 2026-12-02: chose \"Document only\" after the NTK-KI-14 check of Rolla's own-delete strip"
tags: [sync, custom-tags, files]
related: ["[[Decisions]]", "[[Custom tags]]", "[[core-sync]]", "[[Known Issues]]", "[[Network is allowed for LAN tag sync only]]"]
---

# A tag deleted on the phone is stripped from its files at once

**Decision:** Rolla keeps stripping a deleted custom tag's ID from its own files at delete time (Manage tags' delete,
paired or not), and does not wait for the sync answer. It does not add a record of which songs a delete stripped, so it
never gives a stripped file the ID back. Checked against hub issue NTK-KI-14 on 2026-12-02; the user chose to document
the one gap below instead of building a fix.

**Why it is needed at all:** YPS leaves out of a sync answer every file op the requesting client caused (`TagRegistry`
filters by origin), so YPS never sends this phone's own delete strip back to it. Hub contract: `../docs/04
Integration/Contracts/NTK Tag Sync API.md` § Behaviour (NTK hub, outside this repository).

**How Rolla meets the contract's rules** (YPS `TagMerge` delete mapping):
- **Strip the ID the delete maps to after the answer's remaps.** Met in effect. The phone's files only ever carry the
  phone's current ID, and the delete removes it from every carrying file and every link before the sync. A later remap
  of that ID from another client then finds nothing (pinned by
  `TagFileUpdatePlannerTest.ownDelete_fileStrippedAtDeleteTime_remapOfTheDeletedIdQueuesNothing`). A queued add of the
  deleted ID is remapped onto the mapped ID, and Apply's `∩ known` keeps it out of the file because YPS deleted that ID
  (`ownDelete_pendingAddRemappedOntoTheDeletedMappedId_isNeverWritten`).
- **Strip exactly once.** Met: the delete rewrites each carrying file once (`ManageCustomTagsViewModel.runLoop`,
  pinned by `ManageCustomTagsViewModelTest.delete_allMp3_removesIdFromEveryFileAndEntry`).
- **A lost answer.** Harmless for Rolla: the strip happened before the sync, so a lost delete answer, or a lost earlier
  rename or create answer, takes nothing from this phone's files. (AFE strips after the answer and records this case as
  a known issue.)

**Device check (owner walk, 2026-12-02, passed):** a throwaway tag ticked on a copied track and synced, then deleted
in Manage tags with write consent: the track's chip was gone, its file's `ROLLA_TAGS` no longer held the ID, and the
next sync brought no "Update N tracks" banner while YPS showed the tag deleted.

**Known limit (accepted):** **skip the strip when the mapped ID is still live** (YPS rulings Y10, Y5.1) is not met. When
another client joined the deleted tag into a tag this phone kept, YPS skips the delete and keeps the joined tag; this
phone's files that carried the deleted ID have already lost it and do not get the kept ID. Only a queued add of the
deleted ID lands on the kept ID
(`ownDelete_mappedIdStillLive_pendingAddIsWrittenButAStrippedFileIsNotRestored`). It takes two clients editing the same
tag between syncs, and the result is what the phone's user asked for on the phone's files. Listed in [[Known Issues]].

**If it is ever fixed:** Room v10 would record each delete's stripped songs (kind, ID, song IDs). An answer whose
mapped ID is still live in its lists would then queue rows that add that ID to those songs, in the same transaction as
the answer's file ops.

**Rejected:** stripping only after the sync answer, as AFE does. It would stop the strip from working on an unpaired
phone and change Manage tags' delete flow.
