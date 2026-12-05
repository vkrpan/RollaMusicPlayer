---
type: concept
summary: "OLED-black dark theme, one blue accent, rounded surfaces; tokens and kit in :core:designsystem."
aliases: ["One UI redesign", "Visual style"]
tags: [design, ui]
sources: ["[[sources/claude-md]]", "[[sources/oneui-redesign-spec]]"]
updated: 2026-12-05
---
# One UI design system

OLED-black dark theme, one blue accent, rounded surfaces; tokens and kit in :core:designsystem.

One UI–inspired dark: a true-black OLED background, a single blue accent, heavily rounded surfaces, a floating pill
mini-player and a six-tab Home with no bottom navigation ([[claude-md]]). Values live in [[oneui-redesign-spec]]
§5–§6, rules in `.claude/rules/ui-style-guide.md`, tokens and the kit in [[module-core-designsystem]]. Every screen builds
from tokens and the kit, never from hard-coded values.

**Binding user decisions** (2026-10-06, [[oneui-redesign-spec]] §2):
- The UI says "Tracks", code says `Song` ([[song-not-track]]); the UI says "Equaliser", code says `Equalizer*`; the
  app title is "Rolla Music", never Samsung branding.
- Accent `#2F6FF0` instead of the reference's `#377AFF`, because white text on it reaches 4.51:1. Blue text is always
  `accentText`, destructive text `destructiveText`, each nudged until it passes 4.5:1 on sheets.
- Custom thin-stroke `RollaIcons`, never Material icons; the system font.
- Two touch targets below 48 dp, accepted for the exact look: the EQ slider columns (`eqColumnPitch`) and the A–Z rail
  (`fastScrollWidth + fastScrollEnd`); both keep semantic actions ("Jump to X", per-band increase/decrease).
- The widget keeps ±15 s and its own palette ([[module-feature-widget]]).

**How it is held in place:**
- `ContrastTest` pins every documented colour pairing (4.5:1 text, 3:1 non-text); `TokenInvariantsTest` guards the
  derived layout tokens.
- Calibration over adb on the reference phone (2026-10-31, Phase 7): geometry within ±2 dp, flat colours within ±3 per
  channel; changed rows are marked "(calibrated …)" in the spec, evidence in `docs/design/calibration/`.
- detekt and `checkNoMaterialIcons` enforce the icon rule; code review enforces the rest ([[agent-code-reviewer]]).

**Structure it introduced** (Phases 1–7, 2026-10-06 to 2026-11-04, [[development-history]]): the `Home` start
destination and pager ([[module-app]]); the mini-player as an overlay that every list pads for with
`homeListBottomPadding()`; Folders and the A–Z rail on the library order ([[module-feature-library]],
[[module-core-common]]); a real queue sheet ([[module-feature-player]]); no dead controls. Later work adds rows to the
same spec: tag chips ([[custom-tags]]) and the `fingerprint` style ([[tag-sync]]).

**Non-goals:** decorative settings rows, cast, a sort menu, colour from artwork, queue editing, a calibrated light
theme (the light theme has parity values but no reference).

## Related
[[claude-md]], [[oneui-redesign-spec]], [[module-core-designsystem]], [[module-core-ui]], [[module-app]],
[[song-not-track]], [[development-history]], [[per-track-artwork]]
Vault: [[One UI redesign decisions]], [[Build UI from tokens and the kit]], [[UI style guide]], [[Touch-target exceptions]], [[Calibration tolerances]], [[Home replaces the bottom navigation]]

## Disagreements & open questions
- [[claude-md]]'s Notes say "Use Material Design 3 components throughout", while the UI style guide says to
  use the kit and never call the M3 component it wraps (`TopAppBar`, `Button`, `ModalBottomSheet` …). The kit wraps
  M3, so the style guide is the more precise rule; the Notes line reads as outdated.
- The spec still names M3 widgets in two places the code has replaced with kit components (the queue sheet, "Save as
  preset"); see [[oneui-redesign-spec]]. Code wins.
