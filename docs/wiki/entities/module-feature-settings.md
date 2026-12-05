---
type: entity
summary: "App settings, manual rescan, Privacy, About and Licenses."
aliases: [":feature:settings"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :feature:settings

App settings, manual rescan, Privacy, About and Licenses.

Theme, dynamic colour, playback speed, skip silence, the manual rescan (which also clears the artwork cache), and the
Privacy, About and Licenses screens.

- **Owners:** ui-builder + viewmodel-architect ([[agent-module-ownership]]).
- **Look** ([[oneui-redesign-spec]] §8.6): "Rolla Music settings"; `sectionHeader` labels over `large` cards; blue
  values under labels, no chevrons; only the existing rows, never decorative toggles.
- Rescan clears the artwork cache so changes made by other apps show ([[per-track-artwork-spec]]).

## Related
[[claude-md]], [[ownership-map]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[feature-settings]], [[Settings]], [[Settings toggles rejected]]
