---
type: entity
summary: "One UI theme tokens (colour, type, shape, dimensions) and the model-agnostic component kit."
aliases: [":core:designsystem"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase2-plan]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/oneui-redesign-spec]]"]
updated: 2026-12-05
---
# :core:designsystem

One UI theme tokens (colour, type, shape, dimensions) and the model-agnostic component kit.

Tokens (`Color`, `Type`, `Shape`, `RollaDimens`), `RollaIcons` and the One UI component kit (`OneUiTopBar`,
`ContentPanel`, `OneUiPillButton`, `OneUiDialog`, sliders, the A–Z rail …) ([[one-ui-design-system]]).

- **Owner:** m3-design-system-agent ([[agent-module-ownership]]). No hard-coded colours, sizes or type elsewhere.
- `LabelChip` (2026-11-10): a display-only chip sharing `PillChip`'s look, which wraps instead of ellipsizing; used
  for custom tag chips ([[custom-tags]]).
- **Custom tags phase 4:** `TagChip`, `TagChipLine` ("+N"), `RemovableChip` and their tokens ([[custom-tags-phase4-plan]]).
- **From the redesign spec** ([[oneui-redesign-spec]] §5–§6): `theme/` (`Color.kt` Material roles plus semantic
  extensions, `Type.kt` semantic styles, `Shape.kt`, `Dimens.kt` `RollaDimens` with calibrated and derived layout
  tokens), `icon/RollaIcons.kt` (24 × 24 line icons at 1.6 stroke, solid transport glyphs), `component/` (the kit),
  `motion/`. Also `LocalMiniPlayerInset` and `homeListBottomPadding()` (`component/MiniPlayerInset.kt`), the only way
  a list pads for the floating pill, and `FastScrollRail` / `FastScrollContainer` with the pure index logic in
  `FastScrollIndex.kt`. `ContrastTest` and `TokenInvariantsTest` pin the pairings and clamps.

## Related
[[claude-md]], [[ownership-map]], [[one-ui-design-system]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[core-designsystem]], [[One UI redesign decisions]], [[Build UI from tokens and the kit]], [[Touch-target exceptions]], [[Calibration tolerances]], [[UI style guide]], [[Focused dialog text fields]], [[ModalBottomSheet under the status bar]]
