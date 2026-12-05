---
type: entity
summary: "The 8-band equaliser screen: sliders, presets and the response curve."
aliases: [":feature:equalizer"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/module-agent-definitions]]", "[[sources/oneui-redesign-spec]]"]
updated: 2026-12-05
---
# :feature:equalizer

The 8-band equaliser screen: sliders, presets and the response curve.

The equaliser screen: band sliders, presets and a gains-driven response curve. There is no live `Visualizer`, which
would need `RECORD_AUDIO`, which conflicts with the privacy-first rule ([[offline-privacy-architecture]]). The effect itself lives in [[module-core-media]]. UI copy says
"Equaliser"; code says `Equalizer*`.

- **Look** ([[oneui-redesign-spec]] §8.5): an enable card, the slider card (nine columns spread to
  `eqColumnEdgeInset`, grid lines, value and frequency labels; the curve shows only while dragging), the two-column
  preset chip grid (Balanced … Custom, then saved presets), the caption, and "Save as preset" in the Custom state.
  The columns are one of the two accepted under-48 dp touch targets ([[one-ui-design-system]]).
- **Owner:** equalizer-agent owns its state and logic (and the effect in [[module-core-media]]); ui-builder takes
  layout-only changes to the screen; viewmodel-architect does not own its ViewModel (2026-12-05,
  [[agent-module-ownership]], [[module-agent-definitions]]).

## Related
[[claude-md]], [[ownership-map]], [[offline-privacy-architecture]], [[module-core-media]], [[agent-module-ownership]],
[[module-agent-definitions]], [[oneui-redesign-spec]], [[one-ui-design-system]]
Vault: [[feature-equalizer]], [[Equaliser]], [[Equaliser visualizer rejected]]

## Disagreements & open questions
- Resolved 2026-12-05: before, the [[claude-md]] quick map gave the module to equalizer-agent while the `:feature:*`
  lines gave its screen to ui-builder and its ViewModel to viewmodel-architect; the agents' descriptions now split it
  as above.
