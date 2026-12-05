---
type: entity
summary: "Now Playing, the floating mini-player and the queue sheet."
aliases: [":feature:player"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/oneui-redesign-spec]]", "[[sources/queue-restore-spec]]"]
updated: 2026-12-05
---
# :feature:player

Now Playing, the floating mini-player and the queue sheet.

Now Playing, the floating pill mini-player and the queue sheet. Consumes [[module-core-media]].

- **Owners:** ui-builder + viewmodel-architect ([[agent-module-ownership]]).
- **Custom tags phase 4:** Now Playing shows the track's tag chips ([[custom-tags-phase4-plan]]).
- **Mini-player** ([[oneui-redesign-spec]] §8.3): a `miniPlayerContainer` pill with round art, a marquee title, then
  previous · play/pause · next · queue; a tap opens Now Playing with a shared-element artwork transition.
- **Now Playing** (§8.4): the static gradient background; collapse, Volume (the system volume panel), Equaliser and ⋮
  (Edit tags, Go to album, Go to artist, Settings); the artwork; the Queue / heart / + row; a thin seek bar; shuffle ·
  previous · play · next · play order, with state descriptions.
- **Queue sheet** (§11): a full-height `OneUiBottomSheet` in playback order; the current item in `accentText`; a tap
  jumps and keeps the sheet open; no reorder or removal (non-goal). After a restart it shows the restored queue
  ([[playback-queue-restore]], [[queue-restore-spec]]).

## Related
[[claude-md]], [[ownership-map]], [[module-core-media]], [[agent-module-ownership]], [[oneui-redesign-spec]], [[playback-queue-restore]]
Vault: [[feature-player]], [[Now Playing and mini-player]], [[Shared element outside the NavHost]]
