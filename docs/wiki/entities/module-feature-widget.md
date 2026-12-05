---
type: entity
summary: "The Glance home-screen widget: artwork, progress, 15-second skip and playback controls."
aliases: [":feature:widget"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/oneui-redesign-spec]]", "[[sources/per-track-artwork-spec]]"]
updated: 2026-12-05
---
# :feature:widget

The Glance home-screen widget: artwork, progress, 15-second skip and playback controls.

The Jetpack Glance widget: the current track's own artwork (or the white note), title and artist, a progress bar, and
previous · −15 s · play/pause · +15 s · next; a body tap opens the app. Updated through [[module-core-media]]'s
`PlaybackUpdateHook`; it keeps its own palette, because Glance cannot read Compose tokens.

- **Owner:** widget-agent ([[agent-module-ownership]]).
- **Layout** ([[oneui-redesign-spec]] §13, Phase 6c): a black card, 24 dp radius; a 69 dp artwork box, hidden below
  339 dp so the five controls each keep 48 dp (minimum width 260 dp); a centred mode when the launcher reports enough
  height and a filled mode otherwise; a 3 dp bar `#2F6FF0` on `#646466` (the reference's `#333333` fails 3:1).
  Sizes are `RollaDimens.widget*`; colours are its own palette in `colors.xml` and `MusicWidgetTheme.kt`, kept equal
  by `WidgetPaletteTest`. One row by default (`targetCellHeight="1"`, `minResizeHeight` 70 dp).
- **Artwork:** the per-track value through the shared cache; a decoded bitmap reloads after a save
  ([[per-track-artwork-spec]]).

## Related
[[claude-md]], [[ownership-map]], [[module-core-media]], [[agent-module-ownership]], [[oneui-redesign-spec]]
Vault: [[feature-widget]], [[Home-screen widget]], [[Widget design rules]], [[Widget actions]]
