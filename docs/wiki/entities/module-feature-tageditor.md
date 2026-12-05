---
type: entity
summary: "Tag reading and writing (MP3, FLAC, M4A), scoped-storage consent, single and batch editors."
aliases: [":feature:tageditor"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase1-plan]]", "[[sources/custom-tags-phase2-plan]]", "[[sources/custom-tags-phase3-plan]]", "[[sources/tag-sync-roadmap]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-c-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :feature:tageditor

Tag reading and writing (MP3, FLAC, M4A), scoped-storage consent, single and batch editors.

ID3 / Vorbis / MP4 tag IO (jaudiotagger), scoped-storage write consent, the single-track and batch editors, Change and
Remove artwork, and Set/Remove artwork for a Tracks-tab selection ([[per-track-artwork]]).

- **Owners:** tag-editor-agent (IO, consent), ui-builder (screens) ([[agent-module-ownership]]).
- **Look** ([[oneui-redesign-spec]] §8.7): fields are `OneUiTextField`s on `surfaceContainer` cards; the single
  editor's header card shows the artwork and the Change and Remove artwork pills; Cancel is tonal, Save filled with a
  progress ring; batch rows pair a field with an apply switch.
- **Artwork** ([[per-track-artwork-spec]]): `TagWriter.writeArtwork` (deletes every picture, writes one front cover)
  and `removeArtwork`; `SelectionArtworkViewModel` runs a Tracks-tab Set or Remove for many files (one consent, one
  file at a time, "K of N"); `TagSaveFinalizer` drops the saved tracks' cache entries, then refreshes playback.
- **Shared tag helpers** moved to [[module-core-tagio]] (2026-11-09).
- **Custom tags** (2026-11-10): both editors host the picker. The single editor writes `ROLLA_TAGS` only when the
  ticks changed, keeping unknown IDs read from the editable copy; the batch editor adds the chosen tags to every MP3 or
  FLAC and never removes; other formats show disabled rows ([[custom-tags]]).
- **Manage tags (custom tags phase 3):** package `managetags` (screen, ViewModel, SAF list-file IO). The editors link
  to it from the picker, prune ticks to the known tags on return, and the single editor saves only the user's own tick
  changes onto the file's current `ROLLA_TAGS` ([[custom-tags-phase3-plan]], [[custom-tags]]).
- **Tag sync, phase B** ([[tag-sync-phase-b-plan]]): `managetags/pairing` holds the pairing screen (found PCs or a
  typed address, the full fingerprint in 16 groups of 4, the 6-digit code); Manage tags ⋮ gains "Pair with PC",
  "Sync with PC" and "Unpair" (`ManageMenu`), and a status line ("Last synced 14:32 · 2 new tags", "PC not
  reachable", "Not paired with a PC") ([[tag-sync]]).
- **Tag sync, phase C** ([[tag-sync-phase-c-plan]]): `SongTagRewriter`, the per-song rewrite shared by delete and
  Apply; the banner "Update N tracks for synced tag changes · Apply" with one batched write consent; a paired import
  runs inside the engine's `runExclusive`; the Unpair dialog warns that deleted tags may return after a new pairing.
- **Depends on** [[module-core-sync]] (since phase B).

## Related
[[claude-md]], [[ownership-map]], [[per-track-artwork]], [[agent-module-ownership]], [[tag-sync]], [[module-core-sync]], [[oneui-redesign-spec]], [[per-track-artwork-spec]]
Vault: [[feature-tageditor]], [[Tag editor]], [[Tag writes go through a cache copy]], [[Set artwork for many tracks from the selection menu]]
