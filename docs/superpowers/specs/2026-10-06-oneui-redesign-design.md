# One UI redesign: design spec

- **Date:** 2026-10-06
- **Branch:** `feat/oneui-redesign`
- **Status:** **approved by the user on 2026-10-06** (spec and measurements). Next step: the implementation plan.
- **Reference:** the screenshots in `media player example/` (Samsung Music, One UI). Raw color and geometry
  data is in [`docs/design/oneui-measurements.md`](../../design/oneui-measurements.md).

## 1. Goal and success criteria

Make RollaMusicPlayer look and behave like the reference screenshots as closely as project constraints allow. That covers
colors, typography, shapes, tabs, buttons and controls, and every screen.

Done means all of the following:

1. Every screen with a reference screenshot passes the device calibration check in §14. On the same phone, key geometry
   is within ±2 dp and token colors match the measured values (or the documented AA-safe substitute).
2. Screens without a reference screenshot use only the new tokens and the component kit. Nowhere in the app is a visual value hardcoded.
3. The three formerly cut features ship working: the tab bar, Folders and the A–Z rail.
4. No dead controls. Every visible button does something real (§12).
5. All gates are green (§15), including the no-INTERNET release-manifest check. WCAG AA holds for every text pairing.

## 2. User decisions (binding)

| Decision | Choice |
|---|---|
| Approach | Tokens and components first, then screens, then new tabs |
| Formerly cut features | Build all three: center-weighted tab bar (replaces the M3 bottom nav), Folders tab, A–Z fast-scroll rail |
| Library tab label | **"Tracks"** in the UI, including counts such as "74 tracks". The domain model stays `Song`; only user-facing strings change. |
| Widget | Keeps prev · −15 s · play/pause · +15 s · next. Adopts the example's visual style only. |
| Icons | Custom thin-stroke `ImageVector`s, not Material icons |
| Accent blue | AA-safe **`#2F6FF0`** with white text (4.51:1) instead of the screenshot's `#377AFF` (3.9:1) |
| Calibration | Over adb, on the phone that took the screenshots |
| Queue button | Build a real queue sheet |
| App title | "Rolla Music". Never "Samsung Music" or any Samsung branding. |
| Touch targets | EQ slider columns (28.7 dp) and the A–Z rail (30 dp) are accepted below 48 dp to keep the exact look (§5.4) |
| Spelling | The UI says "Equaliser" (British, matching the reference). Code identifiers stay `Equalizer*`. |
| Font | System default. On the Samsung reference device that renders as One UI's own font. No bundled font. |
| Agents | The orchestrator is the main session, running Opus 5.5 by the user's choice (Fable was considered and not kept). All implementation and review subagents are dispatched with `model: "opus"`. The orchestrator verifies every result before accepting it. |
| Commits | Only when the user explicitly asks. This applies to this spec too. |

## 3. Non-goals

- No settings rows that exist only in the screenshot (sleep timer, crossfade, lock-screen control, queue settings,
  duplicate-song rule, manage tabs, external-device start). These follow the standing "no decorative toggles"
  principle. Only existing settings rows are restyled.
- No cast or "play on other device" icon on Now Playing. The app is offline.
- The "Name" sort label stays a static label. No sort menu.
- No palette-from-artwork color extraction. The Now Playing gradient is static tokens.
- No queue reordering or removal. The queue sheet is view plus tap-to-jump.
- SD-card volumes are not told apart in Folders (§9.4).
- The light theme gets full token parity but is not calibrated against a reference, since none exists.

## 4. Architecture overview

| Concern | Module | Notes |
|---|---|---|
| Color, type, shape and dimension tokens | `:core:designsystem` (`theme/`) | `Color.kt`, `Type.kt`, `Shape.kt`, new `Dimens.kt`, `Theme.kt` |
| Icon set | `:core:designsystem` (`icon/RollaIcons.kt`) | Model-agnostic `ImageVector`s |
| One UI component kit | `:core:designsystem` (`component/`) | Model-agnostic composables (§6) |
| Model-aware rows and cards | `:core:ui` | `SongListItem`, `PlaylistRow`, `AlbumRow`, `ArtistRow`, `AlbumCard`, new `FolderRow`, `FeatureCard`, `SongSelectionState` |
| Home shell (header, tab row, pager) | `:app` (`home/`) | Composes tab contents from the features. The only place allowed to know every feature. |
| Tracks / Albums / Artists / Folders tab content, FolderDetail | `:feature:library` | Each tab is a stateful composable with its own ViewModel |
| Favourites / Playlists tab content | `:feature:playlists` | Same |
| Mini-player, Now Playing, queue sheet | `:feature:player` | |
| Queue state, skip-to-index | `:core:media` (`PlaybackController`) | |
| Folder column, migration v4, new DAO queries | `:core:database` | |
| Folder path extraction, backfill | `:core:data` (scanner, `LibraryIndexer`) | |
| `Folder` model, `Artist.artworkUri` | `:core:model` | Update `model-vocabulary.md` at the same time |

The dependency rules are unchanged: features never depend on each other, and `:core` never depends on a feature.

## 5. Tokens

### 5.1 Colors

Dark is the primary theme. Light is derived parity. Every value below replaces the current one in `Color.kt`.
The WCAG notes in `Color.kt` must be rewritten to match these pairings.

**Material roles**

| Role | Dark | Light | Notes |
|---|---|---|---|
| `background` | `#000000` | `#F4F4F6` | |
| `onBackground` | `#FCFCFE` | `#111113` | |
| `surface` | `#000000` | `#F4F4F6` | Same as background in One UI |
| `onSurface` | `#FCFCFE` | `#111113` | |
| `surfaceVariant` | `#2D2D2F` | `#E8E8EA` | |
| `onSurfaceVariant` | `#9B9B9D` | `#646467` | Dark 6.45:1 on `#171719` and 4.95:1 on `#2D2D2F`. Light 5.37:1 on `#F4F4F6` and 4.82:1 on `#E8E8EA`. |
| `surfaceContainerLowest` | `#000000` | `#FFFFFF` | |
| `surfaceContainerLow` | `#0F0F10` | `#FAFAFB` | |
| `surfaceContainer` | **`#171719`** | `#FFFFFF` | Panel, cards, EQ card |
| `surfaceContainerHigh` | **`#2D2D2F`** | `#E8E8EA` | Circle buttons, unselected chips, sheets, dialogs, menus |
| `surfaceContainerHighest` | **`#333333`** | `#EBEBED` | A–Z rail track |
| `primary` | **`#2F6FF0`** | `#2F6FF0` | AA-safe substitute for `#377AFF`. White on it is 4.51:1. As a non-text element on `#171719` it is 3.97:1. |
| `onPrimary` | `#FFFFFF` | `#FFFFFF` | Replaces the dark navy `#001B3F` |
| `primaryContainer` / `onPrimaryContainer` | `#1E3A66` / `#D6E2FF` | `#D6E2FF` / `#001A41` | Unchanged |
| `secondary` / `onSecondary` | `#9B9B9D` / `#000000` | `#646467` / `#FFFFFF` | |
| `secondaryContainer` / `onSecondaryContainer` | `#2D2D2F` / `#FCFCFE` | `#E8E8EA` / `#111113` | |
| `tertiary` / `onTertiary` | `= primary / onPrimary` | same | |
| `outline` | `#5A5A5C` | `#8A8A8E` | |
| `outlineVariant` | **`#3A3A3C`** | `#DEDEE0` | Dividers |
| `error` / `onError` | `#FF5A5A` / `#000000` | `#BA1A1A` / `#FFFFFF` | Unchanged |

**Semantic extensions.** These are `ColorScheme.xxx` getters that branch on `LocalRollaDarkTheme`, like the existing ones.

| Token | Dark | Light | Use |
|---|---|---|---|
| `accentText` | `#6094FF` | `#1F5FE0` | Blue value and link text (settings values, the slider value, active queue item). The measured `#5B8FFD` is nudged to `#6094FF`, because the measured value only reaches 4.45:1 on `#2D2D2F` sheets. Dark is 6.12:1 on `#171719` and 4.70:1 on `#2D2D2F`. Light is 5.57:1 on white and 4.55:1 on `#E8E8EA`. **Never use `primary` for text.** |
| `destructiveText` | `#FF6060` | `#BA1A1A` | Destructive text and icons: "Delete" in dialogs, "Remove from playlist" in the options sheet. Dark `error` (`#FF5A5A`) only reaches 4.49:1 on `#2D2D2F` sheets and dialogs, so it is nudged like `accentText`. Dark is 4.64:1 on `#2D2D2F`, light 5.28:1. `error` stays the non-text colour. **Never use `error` for text** (amended 2026-10-18, Phase 6a ruling P2). |
| `tabUnselected` | `#7E7E80` | `#646467` | Unselected tab labels. 5.18:1 on black, 5.37:1 on `#F4F4F6`. |
| `labelSecondary` | `#A4A4A6` | `#646467` (= light `onSurfaceVariant`) | Secondary labels on the panel and the EQ card: the sort label, the EQ band value and frequency labels. Dark 7.19:1 on `#171719`; light 5.90:1 on white. (calibrated 2026-10-31; Phase 7 ruling P13; measured `#A4A3A9`) |
| `eqCaption` | `#E6E6E6` | `#111113` (= light `onSurface`) | The EQ preset caption on the screen background. Dark 16.83:1 on `#000000`; light 17.17:1 on `#F4F4F6`. (calibrated 2026-10-31; Phase 7 ruling P13) |
| `artworkPlaceholder` | `#454547` | `#E6E6E8` | List thumbnails, feature cards, folder thumbs |
| `artworkPlaceholderLarge` | `#3B3B3B` | `#E9E9EB` | Now Playing artwork placeholder |
| `artworkPlaceholderGlyph` | `#FCFCFE` | `#7A7A7E` | The note glyph on placeholders. Dark: 9.34:1. Light: 3.43:1 (white on light gray would only reach 1.4:1). |
| `sheetArtworkPlaceholder` | `= artworkPlaceholder` (`#454547`) | `#FFFFFF` | The placeholder inside a sheet or dialog: `OneUiBottomSheet` and `OneUiDialog` provide it to `ArtworkPlaceholder`. Light `#E6E6E8` on the `#E8E8EA` sheet was 1.02:1; white is 1.22:1 and its glyph 4.27:1 (Phase 7 F2). |
| `dialogFieldContainer` | `= surfaceContainerHighest` (`#333333`) | `#FFFFFF` | The name field in dialogs (`OneUiDialogField`). Light `#EBEBED` on the `#E8E8EA` dialog was 1.02:1; white is 1.22:1 (Phase 7 F2). |
| `folderBadgeStroke` / `folderBadgeFill` | `#FFFFFF` / `#000000` | same | The `FolderBadge` outline and its fill on folder thumbnails. The same in both themes, because the badge sits on artwork, not a theme surface (amended 2026-10-12, Phase 4b ruling 5). |
| `miniPlayerContainer` | `#282035` | `#E9E4F2` | Mini-player pill |
| `miniPlayerArtPlaceholder` | `#504C5A` (opaque) | `#000000` at 10 % alpha | Art circle over the pill. Dark was white at 18 % alpha (`#4F4859` over the pill); it is now the measured `#504C5A`, opaque. (calibrated 2026-10-31) |
| `miniPlayerArtGlyph` | `#FCFCFE` | `#707074` | Note glyph on the mini-player art circle. 8.12:1 dark on `#504C5A` (calibrated 2026-10-31; was 8.53:1) and 3.16:1 light over the composited circle. White would only reach 1.6:1 in light (Phase 1 audit). |
| `sliderInactiveTrack` | **`#646466`** | `#8A8A8E` | EQ, seek-free sliders, settings slider, switch-off track. Raised from the measured `#5F5F61` so it clears the 3:1 non-text floor (3.03:1 on `#171719`). It still matches the measured switch-off track `#646368`. |
| `switchThumb` | `#FCFCFE` | `#FFFFFF` | One UI switch thumb. ≥3:1 on both the on and off tracks. |
| `fastScrollTrack` | `#333333` | `#F0F0F2` | A–Z rail |
| `fastScrollIndex` | `= onSurfaceVariant` | same | A–Z letters. Dark 4.55:1 on `#333333`; light 5.18:1 on `#F0F0F2`. |
| `eqGridLine` | `#1D1D1F` | `#EEEEF0` | Faint horizontal EQ grid |
| `seekTrackActive` | `#FCFCFE` | `#111113` | Now Playing seekbar active part and thumb |
| `seekTrackInactive` | `#FFFFFF` at **37 %** | `#000000` at **44 %** | Now Playing seekbar remainder. Raised from 30 % / 25 % (2.6–2.7:1 / 1.8:1 on the gradient) to clear 3:1 over both `middle` and `washEnd` (Phase 1 audit). |
| `nowPlayingGradient` | top `#080808` (calibrated 2026-10-31; was `#000000`) → `#120F16` at 55 % height. Bottom wash: left `#231C2C`, right `#293332`. | top `#FFFFFF` → `#F7F5FA` at 55 %. Bottom wash: left `#EFE9F5`, right `#E9F1EF`. | Exposed as a small data class with a `Modifier.nowPlayingBackground()` helper (§6). The reference's darker right side and its stronger mid-bottom wash are accepted deviations of the decorative shape (Phase 7 ruling P11 g, Δ ≤ 13 per channel). |
| `tagChipContainer` | `= surfaceContainerHigh` (`#2D2D2F`) | `= surfaceContainerHigh` (`#E8E8EA`) | The fill of a custom tag chip (`TagChip` Tonal, the "+N" chip, a Tonal `RemovableChip`) in track rows, on Now Playing and in the Find tracks strip (custom tags phase 4, 2026-11-12). |
| `tagChipLabel` | `= onSurface` (`#FCFCFE`) | `= onSurface` (`#111113`) | A tag chip's label on `tagChipContainer`: dark 13.41:1, light 15.41:1. |
| `subTagChipBorder` | `= onSurfaceVariant` (`#9B9B9D`) | `= onSurfaceVariant` (`#646467`) | The 1 dp outline of a subtag chip (`TagChip` Outline, an Outline `RemovableChip`), which has no fill. Non-text, 3:1: dark 6.45:1 on `surfaceContainer`, 7.57:1 on `background`, 4.69:1 or more on the Now Playing stops; light 5.90:1, 5.37:1, 4.96:1 or more. |
| `subTagChipLabel` | `= onSurface` (`#FCFCFE`) | `= onSurface` (`#111113`) | A subtag chip's label, on whatever the unfilled chip sits on: dark 17.47:1 on `surfaceContainer`, 20.49:1 on `background`, 12.70:1 or more on the Now Playing stops; light 18.86:1, 17.17:1, 15.85:1 or more. |
| `widget*` | see §13 | — | Glance cannot read Compose tokens. The widget keeps its own mapped `ColorProvider`s. |

`miniPlayerContainer` must be re-audited. Text on the pill is `onSurface` in both themes: dark `#FCFCFE` on `#282035` is 14.6:1, and light `#111113` on `#E9E4F2` is about 15:1.

### 5.2 Typography

The font family is `FontFamily.Default`. The material roles are reset to One UI sizes, and every semantic style below is
defined explicitly in `Type.kt` (not as an alias of a role) so call sites read `MaterialTheme.typography.<name>`.
Color is always applied at the call site. The sizes were calibrated on the device in Phase 7 (§14); rows marked
"(calibrated 2026-10-31)" record the change.

| Semantic style | Size (sp) | Weight | Line height | Default color | Where |
|---|---|---|---|---|---|
| `appTitle` | 22 | Bold | 28 | onSurface | Home header "Rolla Music" |
| `screenTitle` | 22 | Bold | 28 | onSurface | Pushed screens (Equaliser, Settings, details) |
| `tabSelected` | 23 | Normal | 30 | onSurface | Selected tab |
| `tabUnselected` | 14 | Normal | 20 | tabUnselected | Other tabs. The tab row lerps between the two styles. |
| `sortLabel` | 14 | Medium | 20 | labelSecondary (was onSurfaceVariant; Phase 7) | Sort header "Name" |
| `songTitle` | 17 | Normal | 22 | onSurface | All list row titles |
| `artistName` | 13 | Normal | 18 | onSurfaceVariant | All list row subtitles |
| `rowTrailing` | 13 | Normal | 18 | onSurfaceVariant | "0 tracks" trailing counts |
| `miniPlayerTitle` | 16 | SemiBold | 21 | onSurface | Mini-player title |
| `miniPlayerSubtitle` | 12 | Normal | 16 | onSurface | Mini-player artist (white) |
| `nowPlayingTitle` | 21 | Normal | 27 | onSurface | Now Playing title |
| `nowPlayingArtist` | 14 | Normal | 19 | onSurface | Now Playing artist (white) |
| `metadata` | 11 | Normal | 14 | onSurface | Seek time labels |
| `sectionHeader` | 13 | Medium | 18 | onSurfaceVariant | Settings and sheet section headers |
| `settingTitle` | 17 | Normal | 22 | onSurface | Settings row label |
| `settingValue` | 14 | Normal | 19 | accentText | Blue value under a label |
| `settingSubtitle` | 14 | Normal | 19 | onSurfaceVariant | Gray sub-label |
| `chipLabel` | 17 | Bold | 22 | onPrimary / onSurface | EQ preset chips |
| `caption` | 14 | Normal | 20 | eqCaption (was onSurface; Phase 7) | EQ preset description |
| `eqValue` | 14 | Normal | 18 | labelSecondary (was onSurfaceVariant; Phase 7) | Band value above each slider |
| `eqFrequency` | 12 | Normal | 16 | labelSecondary (was onSurfaceVariant; Phase 7) | Band frequency below each slider |
| `featureCardLabel` | 14 | Normal | 19 | onSurface | Playlist feature card label (centered) |
| `featureCardCount` | 12 | Normal | 16 | onSurfaceVariant | Feature card count (centered) |
| `fastScrollLetter` | 11 | Normal | 13 | fastScrollIndex | A–Z letters |
| `emptyState` | 17 | Normal | 22 | onSurfaceVariant | Empty-state messages |
| `tagChipLabel` | 11 | Medium | 14 | tagChipLabel / subTagChipLabel | Custom tag chips and the "+N" chip (custom tags phase 4, 2026-11-12) |

M3 base roles: `headlineMedium` = 22/Bold, `headlineSmall` = 21/Normal, `titleLarge` = 23/Normal,
`titleMedium` = 17/Normal, `bodyLarge` = 17/Normal, `bodyMedium` = 14/Normal, `bodySmall` = 13/Normal,
`labelLarge` = 14/Medium (buttons), `labelMedium` = 13/Medium, `labelSmall` = 11/Normal. Stock M3 components
(dialogs, menus, buttons) then render at One UI sizes without overrides.

Added 2026-11-18 (tag sync phase B): `Typography.fingerprint`, the only monospace style, for a certificate fingerprint
shown in groups of 4 hex characters on the pairing screen (the owner compares it with the PC's character by character).

### 5.3 Shapes

| Token | Radius | Applied to |
|---|---|---|
| `extraSmall` | 8 dp | Small inner elements |
| `small` | 11 dp | List thumbnails (48 dp box) |
| `medium` | 16 dp | Dialog inner elements |
| `large` | 26 dp | Content panel (top corners only), settings cards, EQ card |
| `extraLarge` | 26 dp | Now Playing artwork (168 dp box; measured ≈25 dp), plus stock M3 dialogs and sheets, which default to `extraLarge` |
| `featureCard` (semantic `Shapes` extension) | 20 dp | Playlist feature cards and album grid cards |
| `CircleShape` | 50 % | Chips, mini-player pill, circle buttons, A–Z rail, switch, thumbs |

### 5.4 Dimensions

A new `Dimens.kt` defines `object RollaDimens`. The sizes were calibrated in Phase 7 (§14; rows marked "(calibrated
2026-10-31)" changed). Screens read these and
never declare private `dp` literals for anything this table covers.

| Name | Value | Name | Value |
|---|---|---|---|
| `screenEdge` | 24 dp | `headerTitleStart` | 24 dp |
| `headerHeight` | 64 dp | `tabRowHeight` | 48 dp, still the tab's touch height (was 56 dp) (calibrated 2026-10-31) |
| `tabSpacing` | 22 dp (was 28 dp) (calibrated 2026-10-31) | `panelTopGap` | 10 dp: panel top ≈ 122 dp below the status bar (ref 120.3), tab → panel ≈ 26 dp (ref 26.3) (was 12 dp, then 8 dp; device re-measure, Phase 7 ruling P22) |
| `panelRadius` | 26 dp | `sortHeaderHeight` | 56 dp |
| `sortHeaderStart` | 19 dp (box start: measured 22 dp glyph start − 3 dp glyph inset in the 24 dp icon box) | `circleButtonSize` | 34 dp |
| `circleButtonGap` | 14 dp | `circleButtonEnd` | 15 dp |
| `circleButtonGlyph` | 18 dp | `listThumb` | 48 dp |
| `listThumbStart` | 18 dp | `listTextStart` | 82 dp |
| `listRowHeight` | 70 dp | `singleLineRowHeight` | 56 dp |
| `dividerThickness` | 1 dp | `overflowGlyph` | 20 dp |
| `fastScrollWidth` | 22 dp | `fastScrollEnd` | 8 dp |
| `miniPlayerHeight` | 60 dp | `miniPlayerSideMargin` | 0 dp: the pill runs edge to edge (was 4 dp) (calibrated 2026-10-31) |
| `miniPlayerArt` | 38 dp | `miniPlayerArtStart` | 11 dp |
| `npArtSize` | 168 dp | `miniPlayerArtGlyph` | 16 dp: the note box on the mini-player's placeholder art, draws ≈ 11.5 dp against the measured 11.7 dp; shown whenever the placeholder is, a failed load too (Phase 7 ruling P19) |
| `npSeekThickness` | 3 dp | `npSeekThumb` | 16 dp |
| `npSeekInset` | 29 dp | `npPlayGlyph` | 40 dp (inside a 64 dp touch target) |
| `npTransportGlyph` | 22 dp: shuffle and play-order (was 26 dp) (calibrated 2026-10-31) | `npActionGlyph` | 23 dp: Queue and the heart (was 26 dp) (calibrated 2026-10-31) |
| `npSkipGlyph` | 24 dp: the transport's previous and next, which draw ≈ 17.3 dp wide (ref 17.7; at 22 dp they drew 15.3) (Phase 7 ruling P22) | `npActionAddGlyph` | 28 dp: the action row's +, which draws ≈ 18.3 dp (ref 18.5; at 23 dp it drew 15) (Phase 7 ruling P22) |
| `eqCardTop` | 16 dp below the top bar | `eqSliderTrack` | 3 dp |
| `eqSliderLength` | 237 dp | `eqThumbDiameter` | 13 dp |
| `sliderThumbRing` (both the EQ and settings sliders) | 2 dp | `eqColumnPitch` | 28.7 dp: the minimum pitch (measured on the 360 dp reference). Since Phase 7 ruling P12 the columns spread so the first and last centres sit `eqColumnEdgeInset` from the screen edges, pitch = (width − 2 × 65 dp) / 8, never below 28.7 dp (was: fixed, the 9 columns centred as a group) |
| `eqGridPitch` | 24 dp | `chipHeight` | 40 dp |
| `chipGap` | 17 dp (between columns) | `chipGridStart` | 28 dp (was 24 dp) (calibrated 2026-10-31) |
| `settingsCardInset` | 10 dp | `settingsRowPadding` | 19 dp |
| `settingsDividerInset` | 16 dp | `settingsSliderTrack` | 14 dp |
| `settingsSliderThumb` | 20 dp | `switchTrackWidth` | 35 dp |
| `switchTrackHeight` | 20 dp (was 17 dp; the re-measure found 60 px, not 50) (calibrated 2026-10-31) | `switchThumb` | 16 dp + `switchThumbInset` 2 dp (was 15 dp + 1 dp) (calibrated 2026-10-31) |
| `checkboxSize` | 20 dp, round (`OneUiCheckbox`, Phase 7) | `checkboxStroke` / `checkboxGlyph` | 2 dp unchecked ring / 14 dp check mark |
| `featureCardSize` | 143 dp | `featureCardGap` | 17 dp |
| `featureCardGlyph` | 61 dp: `MusicNote` draws 0.717 of its box, so ≈ 43.7 dp (was 44 dp) (calibrated 2026-10-31) | `minTouchTarget` | 48 dp |
| `listOverflowEnd` | 26 dp (end of the ⋮ 48 dp box; reaches 4 dp into the rail strip) | `listTrailingEnd` | 43 dp (trailing text end) |
| `listDividerEnd` | = `fastScrollWidth` + `fastScrollEnd` (30 dp) | `featureCardLabelGap` | 8 dp (unmeasured; Phase 7) |
| `featureCardRowStart` | = `listThumbStart` (unmeasured; Phase 7) | `folderBadge` | 20 dp (icon box; measured glyph ~14 × 11 dp at 3.0 px/dp; Phase 4b ruling 5) |
| `folderBadgeInset` | 2 dp (box inset from the thumbnail's bottom-end corner; Phase 4b ruling 5) | `fastScrollLetterSlot` | 16 dp (rail height one label needs, §10; Phase 5 ruling 10) |
| `fastScrollMinRailHeight` | 96 dp (the shortest rail `FastScrollContainer` keeps when a top inset would squeeze it; Phase 5) | `detailArtworkSize` | = `npArtSize` (168 dp): the AlbumDetail/ArtistDetail hero artwork (amended 2026-10-18, Phase 6a ruling 5) |
| `dragLiftElevation` | 6 dp: the shadow a PlaylistDetail row lifts to while dragged (moved from a private constant; amended 2026-10-18, Phase 6a Task 7) | `editorFieldGap` | 8 dp: the tag editors' gap between card items, the side-by-side Year and Track number, and the Save/Cancel pills (unmeasured, no reference; it borrowed `settingsHeaderGap` until Phase 7 Task 5) |
| `fieldSupportingTextGap` | 4 dp: Material 3's gap between a field's container and its supporting text (internal in M3 1.3), which `OneUiTextField` reads to centre a `trailingControl` on the container (Phase 7 Task 5) | `labelChipVerticalPadding` | 9 dp: the display-only `LabelChip`'s top and bottom padding, = (`chipHeight` 40 − the `chipLabel` line height 22) / 2, so a one-line label is exactly `chipHeight` and a wrapped one grows (custom tags phase 2, 2026-11-10) |
| `tagChipHeight` | 18 dp: a custom tag chip's minimum height, with no vertical padding: at the default font size it is 4 dp taller than the `tagChipLabel` line (14 sp), which sits centred; at larger font sizes the line fills the chip and the chip grows with it (custom tags phase 4, 2026-11-12; unmeasured, no reference) | `tagChipHorizontalPadding` | 6 dp: start and end padding inside a tag chip (custom tags phase 4) |
| `tagChipGap` | 4 dp: between tag chips on a line and between the lines of a `TagChipLine`; also the label-to-Close gap in `RemovableChip` (custom tags phase 4) | `tagChipLineTopGap` | 2 dp: from the line above (a row's artist, Now Playing's artist) to the top of its `TagChipLine` (custom tags phase 4) |
| `tagChipBorderWidth` | 1 dp: the subtag chip's outline (`TagChipStyle.Outline`) (custom tags phase 4) | | |
| `widgetCardRadius` | 24 dp (the widget card; matches the launcher's system widget radius) | `widgetCardPaddingStart` | 10 dp (the reference artwork inset) |
| `widgetCardPaddingEnd` | 10 dp (the reference end inset of the last control) | `widgetArt` | 69 dp |
| `widgetArtRadius` | 15 dp (was 12 dp) (calibrated 2026-10-31) | `widgetArtGap` | 10 dp (artwork to the text column) |
| `widgetArtGlyph` | 42 dp (the note box; draws ≈ 30.1 × 23.8 dp against the measured 28.3 × 25.7 dp, both within ±2; was 44 dp, then 40 dp, which drew 22.7 dp wide) (device re-measure, Phase 7 ruling P22) | `widgetControlGlyph` | 28 dp (the transport glyph box; `Play` spans 15.2 of 24 units, so it draws about 18 dp, 17.7 dp against the measured 18 dp) |
| `widgetProgressHeight` | 3 dp | `widgetTitleSize` | 16 sp |
| `widgetArtistSize` | 13 sp | | |
| `topBarEdge` | 11 dp: the top bars' horizontal padding (was 4 dp) (calibrated 2026-10-31) | `detailTitleGap` | 0 dp: back chevron box to the detail title (was 6 dp) (calibrated 2026-10-31) |
| `headerActionIconLarge` | 28 dp: the Playlists header + icon box, draws ≈ 18 dp (calibrated 2026-10-31) | `placeholderGlyph` | 20 dp: the note box on list thumbnails, draws ≈ 14.4 dp (was 24 dp) (calibrated 2026-10-31) |
| `miniPlayerArtTextGap` | 5 dp (was 12 dp) (calibrated 2026-10-31) | `miniPlayerEnd` | 8 dp: grew by the side margin's 4 dp, so the transport keeps its screen-edge distance (was 4 dp) (calibrated 2026-10-31) |
| `miniTransportCompactIcon` | 19 dp: the mini-player Play and Queue icon boxes; previous and next keep `iconSize` (calibrated 2026-10-31) | `npArtGlyph` | 72 dp: the note box on the 168 dp artwork, draws ≈ 51.6 dp (was 60 dp) (calibrated 2026-10-31) |
| `npArtTopGap` | 95 dp below the top of the window content (below the status bar); replaces `npArtTop` (130 dp from the screen top, status bar included), removed in Phase 7 Task 3b (calibrated 2026-10-31) | `npControlEdgeInset` | 19 dp: the action row's and the transport's end 48 dp boxes from the screen edges (centres at 43 dp) (calibrated 2026-10-31) |
| `npTransportInnerCentre` | 111 dp: previous and next centres from the nearer screen edge (calibrated 2026-10-31) | `eqColumnEdgeInset` | 65 dp: the first and last EQ column centres from the screen edges (Phase 7 ruling P12) (calibrated 2026-10-31) |
| `eqCaptionStart` | 52 dp: the EQ preset caption's start from the screen edge (calibrated 2026-10-31) | `eqCardBottomPadding` | 44 dp: the frequency labels' baseline (the digits' bottom) to the slider card's bottom (calibrated 2026-10-31) |
| `eqValueLabelTrackGap` | 14.7 dp: the value labels' baseline (the digits' bottom) to the top of the slider track; the slider's half-thumb track inset counts inside it (Phase 7 ruling P20) | | |
| `chipRowGap` | 14 dp: the visual gap between chip rows (was `chipGap`, 17 dp) (calibrated 2026-10-31) | `settingsSectionGap` | 13 dp: above each settings section header and below the last card (was 24 dp) (calibrated 2026-10-31) |
| `settingsTrailingEnd` | 22 dp: a settings row's end padding for its trailing control (the switch ends 32 dp from the screen edge) (calibrated 2026-10-31) | `settingsSliderInset` | 41 dp: the settings slider track's start and end inside the card, so the track starts 51 dp from the screen edge (the card is inset `settingsCardInset` 10 dp; the first value, 31 dp, measured the 51 dp from the card instead of the screen) (Phase 7 ruling P22) |

(Amended 2026-10-22, Phase 6c ruling 4.) The eleven `widget*` entries size the home-screen widget (§13). The widget's
control cells reuse `minTouchTarget` for their height, and its colours are not tokens: they are the widget's own palette
(§5.1 exempts `widget*`).

**Touch targets.** Glyphs keep their measured visual size, but every interactive element is at least 48 × 48 dp, through
`minimumInteractiveComponentSize()` or padding. Examples: the 34 dp circle buttons, the 40 dp chips and the 35 dp switch (whose
whole row is the target).

**Derived layout tokens.** Each control occupies a 48 dp box, so the measured *visual* gaps and insets above are
reproduced by derived tokens in `RollaDimens`. Lay controls out with these; never use the visual values directly:
`sortHeaderEnd` = `circleButtonEnd` − (48 − `circleButtonSize`)/2 (the end padding before the last circle button's box);
`circleButtonLayoutGap` = `circleButtonGap` − (48 − `circleButtonSize`) (`spacedBy` between circle buttons); and
`chipRowLayoutGap` = `chipRowGap` − (48 − `chipHeight`) = 6 dp (the vertical spacing between chip rows; horizontal spacing stays
`chipGap` because chips are wider than 48 dp; calibrated 2026-10-31, was `chipGap` − 8 = 9 dp). Each one is clamped at 0, and `TokenInvariantsTest` guards the clamps.

There are **two documented exceptions**, where the reference layout leaves less than 48 dp of horizontal room:

1. EQ slider columns. The touch width equals `eqColumnPitch` (28.7 dp); the height is the full 237 dp track.
2. The A–Z rail. The touch width is `fastScrollWidth + fastScrollEnd` (30 dp). A row's 48 dp ⋮ box reaches 4 dp into that
   strip (`listOverflowEnd` 26 dp). The rail is drawn above the list, so the rail wins those 4 dp and the ⋮ keeps 44 dp
   (amended 2026-10-17, Phase 5 ruling 9).

Both still exceed the WCAG 2.2 AA target minimum (24 dp), and both keep full semantic-action alternatives: per-band
increase/decrease, and per-section "Jump to X". This regresses the v1.0 "≥48 dp everywhere" rule for these two controls only.
**The user accepted this exception on 2026-10-06 in exchange for the exact reference look.** Record it in `ui-style-guide.md`
as a documented exception.

### 5.5 Icons (`RollaIcons`)

A new `:core:designsystem/icon/RollaIcons.kt` holds hand-authored `ImageVector`s on a 24 × 24 viewport.

- **Line icons:** 1.6 stroke, round caps and round joins, about 20 dp live area, no fill.
- **Solid glyphs:** filled paths. The reference shows only slight corner rounding; Phase 7 calibration decides whether
  the Skip triangles need it.
- **RTL:** `ChevronBack`, `Sort`, `Queue`, `PlaylistAdd` and `Volume` auto-mirror (parity with the v1.0
  `Icons.AutoMirrored` icons they replace). Transport glyphs, `Shuffle`, `Repeat*` and `PlayOrder` never mirror.

| Icon | Style | Icon | Style |
|---|---|---|---|
| `Search` | line | `More` (⋮, three dots: about 3 dp in the 24 dp top bar, about 2.2 dp at the 20 dp list `overflowGlyph`; Phase 7 calibrates) | solid |
| `Add` (+) | line | `Sort` (down arrow + three lines of decreasing length) | line |
| `Shuffle` | line | `Queue` (three lines + a note with a solid head) | line + solid head |
| `ChevronBack` (`<`, thin) | line | `ChevronDown` (`v`, thin) | line |
| `Volume` (speaker + two arcs) | line | `EqualizerBars` (five vertical bars of varying height) | line |
| `Heart` / `HeartFilled` | line / solid | `PlayOrder` ("A" over a right arrow) | line |
| `Repeat` / `RepeatOne` | line | `Play` / `Pause` | solid |
| `SkipPrevious` / `SkipNext` (bar + two triangles, ⏮ ⏭) | solid | `Replay15` / `Forward15` (widget drawables only; see below) | line |
| `MusicNote` (placeholder glyph) | line, 2.0 stroke | `FolderBadge` (small folder outline) | line |
| `Close`, `Edit`, `Check`, `PlaylistAdd`, `Album`, `Person` | line | `FolderBadgeFill` (the `FolderBadge` outline as one filled shape, drawn under it; Phase 4b ruling 5) | solid |
| `Delete` (bin; symmetric, never mirrors; amended 2026-10-18, Phase 6a) | line | | |

Material icons stay only where no visible One UI equivalent exists, such as the tag-editor form affordances. Each one is listed in the
plan as an explicit exception.

(Amended 2026-10-22, Phase 6c rulings 5 and P5.) `Replay15` and `Forward15` are not `RollaIcons` entries. No Compose screen
uses them, so they exist only as the widget's XML vector drawables `widget_ic_skip_back_15` and `widget_ic_skip_forward_15`.
Each is a line icon (1.6 stroke, round caps and joins, no fill): a ring with an arrowhead, whose gap runs from ten o'clock to
twelve like the usual replay glyph, and the numerals "15" drawn as strokes inside the box x 8–16, y 9–16. The forward ring
mirrors the back ring about x = 12; the numerals stay upright. The widget's other glyphs (`widget_ic_previous`,
`widget_ic_next`, `widget_ic_play`, `widget_ic_pause` and `widget_ic_music_note`) transcribe the geometry of `SkipPrevious`,
`SkipNext`, `Play`, `Pause` and `MusicNote`.

## 6. Component kit (`:core:designsystem/component/`)

These are model-agnostic, take a `modifier`, read only tokens, and come with previews in dark, light and large font. The signatures are
indicative; the plan may refine names, but not responsibilities.

```kotlin
// Home header: bold title left, trailing action icons (each a 48 dp target)
@Composable fun OneUiTopBar(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {})

// Pushed-screen bar: thin "<" chevron + bold title (screenTitle), optional actions
@Composable fun OneUiDetailTopBar(title: String, onNavigateUp: () -> Unit, modifier: Modifier = Modifier,
                                  actions: @Composable RowScope.() -> Unit = {})

// Center-weighted tab row. Selected tab centered; label style lerps tabUnselected→tabSelected and color
// tabUnselected→onSurface using the pager position (current page + offset fraction), so a swipe animates continuously.
// Neighbors clip at the screen edges. No indicator. Tapping a tab animates the pager to it.
@Composable fun OneUiTabRow(titles: List<String>, pagerState: PagerState, onTabClick: (Int) -> Unit,
                            modifier: Modifier = Modifier)

// Edge-to-edge surfaceContainer with panelRadius on the top corners only; fills its caller's space (on Home, down to the
// navigation bar's top: §7.4, Phase 7 ruling P22)
@Composable fun ContentPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)

// "⇅ Name" static label + optional trailing slot (circle buttons)
@Composable fun SortHeader(label: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {})

// 34 dp surfaceContainerHigh circle, onSurface glyph, 48 dp touch target
@Composable fun CircleIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit,
                                 modifier: Modifier = Modifier, enabled: Boolean = true)

// A–Z rail (§10). Pure index logic lives in FastScrollIndex.kt and is unit-tested; the section letter comes from
// :core:common's indexLetter, the same function the library order sorts by (§9.0).
@Composable fun FastScrollRail(sections: List<FastScrollSection>, onSectionSelected: (FastScrollSection) -> Unit,
                               modifier: Modifier = Modifier)

// Overlays a FastScrollRail on a LazyColumn (added 2026-10-17, Phase 5 ruling 7). Shows the rail only while the list can
// scroll; a selection calls listState.scrollToItem(firstIndex + itemOffset). The rail runs from railTopPadding below the
// top (capped so the rail keeps fastScrollMinRailHeight) to railBottomPadding above the bottom. A traversal group.
@Composable fun FastScrollContainer(listState: LazyListState, sections: List<FastScrollSection>, modifier: Modifier = Modifier,
                                    itemOffset: Int = 0, railBottomPadding: Dp = homeListBottomPadding(),
                                    railTopPadding: Dp = 0.dp, content: @Composable BoxScope.() -> Unit)

// Settings slider: 14 dp rounded track (primary active / sliderInactiveTrack), 20 dp thumb with background fill and a
// 2 dp primary ring. Built on M3 Slider with custom track/thumb so semantics and keyboard support are kept.
@Composable fun OneUiSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
                            valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
                            onValueChangeFinished: (() -> Unit)? = null)

// Vertical EQ slider: 3 dp track (primary below the thumb, sliderInactiveTrack above), 13 dp hollow ring thumb
// (2 dp primary ring, surfaceContainer center). Keeps the current a11y semantics (per-band labels, ±step actions).
@Composable fun EqVerticalSlider(value: Float, onValueChange: (Float) -> Unit, valueRange: ClosedFloatingPointRange<Float>,
                                 contentDescription: String, modifier: Modifier = Modifier,
                                 onValueChangeFinished: (() -> Unit)? = null)

// One UI switch: 35×20 dp pill track (primary when on, sliderInactiveTrack when off), 16 dp white thumb with a 2 dp
// inset, spring motion (calibrated 2026-10-31; was 35×17).
// Role.Switch semantics. Use inside toggleable rows with onCheckedChange = null.
@Composable fun OneUiSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier)

// Round 20 dp checkbox (added Phase 7, 6b ruling P4): a primary disc with an onPrimary check when checked, a 2 dp
// onSurfaceVariant ring when not (outline is only 2.60:1 on the panel). onCheckedChange = null when a row owns the click
// (SongListItem's selection mode); with a handler it is Role.Checkbox with a 48 dp target. No direct M3 Checkbox outside
// the kit.
@Composable fun OneUiCheckbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier)

// EQ preset chip: 40 dp pill, chipLabel; selected = primary/onPrimary, unselected = surfaceContainerHigh/onSurface.
// Color animates with a spring (reduced-motion aware, like today).
@Composable fun PillChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier)

// Custom tag chips (added 2026-11-12, custom tags phase 4; component/TagChips.kt). TagChip: display-only, a
// tagChipHeight CircleShape pill, one-line tagChipLabel that ellipsizes, tagChipHorizontalPadding. Tonal (a tag) fills
// tagChipContainer with a tagChipLabel label; Outline (a subtag) has no fill, a tagChipBorderWidth subTagChipBorder
// outline and a subTagChipLabel label.
enum class TagChipStyle { Tonal, Outline }
@Immutable data class TagChipData(val label: String, val style: TagChipStyle)
@Composable fun TagChip(label: String, style: TagChipStyle, modifier: Modifier = Modifier)
// TagChipLine: at most maxLines lines, tagChipGap between chips and lines, start-aligned or centred. Chips that do not
// fit are counted in a Tonal "+N" chip ending the last line (chips are dropped from that line's end until it fits); a
// line's first chip is narrowed and ellipsizes when too wide, or is dropped into "+N" when the room is below
// 2 × tagChipHorizontalPadding + an ellipsis. Callers omit the line when there are no chips. Each chip is composed in
// its own slot when the plan reaches it and measured by intrinsic width (TextMeasurer only for "+N" and the ellipsis).
// The chip ending a line and chips dropped for "+N" are composed but not placed; each pass marks them hidden and they
// clear their own semantics, so their labels reach neither a clickable row's merged description nor TalkBack (the
// test API's unmerged view still lists them, unplaced, under the clearing node). A SubcomposeLayout: no intrinsics,
// never under IntrinsicSize.
@Composable fun TagChipLine(chips: List<TagChipData>, modifier: Modifier = Modifier, maxLines: Int = 1,
                            centred: Boolean = false)
// RemovableChip (the Find tracks filter strip): the LabelChip look (chipLabel, chipHeight, labelChipVerticalPadding)
// plus a trailing RollaIcons.Close at circleButtonGlyph, tagChipGap after the label; the whole chip is one Role.Button
// reading removeLabel, at least minTouchTarget. Tonal fills tagChipContainer; Outline draws the subtag outline. The
// label is one line and ellipsizes; the Close glyph stays.
@Composable fun RemovableChip(label: String, removeLabel: String, onRemove: () -> Unit, modifier: Modifier = Modifier,
                              style: TagChipStyle = TagChipStyle.Tonal)

// Gray rounded box with a centered note glyph (artworkPlaceholder + artworkPlaceholderGlyph)
@Composable fun ArtworkPlaceholder(modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small,
                                   large: Boolean = false, glyphSize: Dp = RollaDimens.placeholderGlyph,
                                   glyph: ImageVector = RollaIcons.MusicNote)

// The folder mark for FolderRow thumbnails: FolderBadgeFill (folderBadgeFill) under FolderBadge (folderBadgeStroke),
// sized folderBadge. The caller places it, inset folderBadgeInset from the bottom-end corner (added 2026-10-12, Phase 4b)
@Composable fun FolderBadge(modifier: Modifier = Modifier)

// Inset hairline in outlineVariant
@Composable fun InsetDivider(startInset: Dp, modifier: Modifier = Modifier, endInset: Dp = 0.dp)

// Now Playing background: vertical base + bottom left→right wash, drawn with drawBehind (no recomposition)
fun Modifier.nowPlayingBackground(gradient: NowPlayingGradient): Modifier

// Sheets, dialogs and menus (added 2026-10-18, Phase 6a ruling 2). Every sheet, dialog and menu in the app uses these.
// Sheet: surfaceContainerHigh, `large` top corners with square bottom corners, statusBarsPadding(), optional
// sectionHeader title (one line, ellipsized). skipPartiallyExpanded opens it at full height (the queue sheet only;
// added 2026-10-21, Phase 6b ruling 1)
@Composable fun OneUiBottomSheet(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, title: String? = null,
                                 skipPartiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit)

// Dialog: surfaceContainerHigh, `large` shape, titleLarge title in onSurface, text in onSurfaceVariant
@Composable fun OneUiDialog(onDismissRequest: () -> Unit, title: String, confirmButton: @Composable () -> Unit,
                            modifier: Modifier = Modifier, dismissButton: (@Composable () -> Unit)? = null,
                            text: (@Composable () -> Unit)? = null)

// Text button: accentText, or destructiveText when destructive (ruling P2)
@Composable fun OneUiTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                                destructive: Boolean = false)

// Filled field, no indicator line, `medium` (16 dp) shape, accentText focused label and cursor. Supporting text is
// onSurfaceVariant, or destructiveText when isError (added 2026-10-21, Phase 6b ruling 1)
@Composable fun OneUiTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                               containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
                               singleLine: Boolean = true, enabled: Boolean = true,
                               keyboardOptions: KeyboardOptions = KeyboardOptions.Default, isError: Boolean = false,
                               supportingText: String? = null, trailingControl: (@Composable () -> Unit)? = null)
// trailingControl (added 2026-10-27, Phase 7 Task 5) sits outside the field at its end, vertically centred on the
// container even while supporting text shows under it (the batch editor's apply switch)

// The name field of a dialog (playlist name, preset name; added Phase 7 F2/F3): a OneUiTextField on
// dialogFieldContainer. When it opens empty it takes focus one frame after the dialog shows, so the keyboard opens
// without a tap; with a name (Rename) it waits for the user's tap, which places the cursor (Phase 7 ruling P37).
@Composable fun OneUiDialogField(value: String, onValueChange: (String) -> Unit, label: String,
                                 modifier: Modifier = Modifier)

// Search field (added 2026-10-21, Phase 6b ruling 1): a minTouchTarget-tall CircleShape pill on surfaceContainerHigh,
// a leading Search glyph and placeholder in onSurfaceVariant, a trailing Close button ("Clear search") only while the
// query is not empty, an accentText cursor, IME action Search calling onSearch
@Composable fun OneUiSearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String,
                                 modifier: Modifier = Modifier, onSearch: () -> Unit = {})
// The same over a TextFieldValue, so the caller owns the cursor (added 2026-10-27, Phase 7 Task 5: Search starts it at
// the end of a restored query)
@Composable fun OneUiSearchField(value: TextFieldValue, onValueChange: (TextFieldValue) -> Unit, placeholder: String,
                                 modifier: Modifier = Modifier, onSearch: () -> Unit = {})

// Pill button (added 2026-10-21, Phase 6b ruling 1): CircleShape, at least minTouchTarget tall, labelLarge label.
// Filled: primary / onPrimary (4.51:1). Tonal: surfaceContainerHigh / onSurface. loading swaps the label for a progress
// ring, ignores taps and announces loadingDescription
@Composable fun OneUiPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                                tonal: Boolean = false, loading: Boolean = false, loadingDescription: String? = null)

// Menu: surfaceContainerHigh, `medium` shape; items in songTitle
@Composable fun OneUiDropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
                                  content: @Composable ColumnScope.() -> Unit)
@Composable fun OneUiMenuItem(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true)

// Sheet action row: singleLineRowHeight; 24 dp icon centred in a listThumb box at listThumbStart, songTitle label at
// listTextStart; destructive tints icon and label destructiveText
@Composable fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                               destructive: Boolean = false)
```

The settings rows in `:feature:settings` (`SettingsSectionHeader`, `SettingsSectionCard`, `SettingsToggleRow`,
`SettingsValueNavRow`, `SettingsSliderRow`, `SettingsRadioOptionRow`) are rebuilt on these components and keep their public API.

## 7. Home shell and navigation

### 7.1 Routes

- Add `@Serializable data object Home : Route` as the **start destination**.
- **Remove** the `Library` and `Playlists` routes and the M3 `RollaBottomNavigationBar`.
- Add `@Serializable data class FolderDetail(val folderPath: String) : Route`. It is reached from the Folders tab, and back is `navigateUp()`.
- Everything else is unchanged. The `rollamusic://search` deep link keeps its base path.

### 7.2 `HomeScreen` (`:app/home/`)

```
┌ status bar ─────────────────────────────────────┐
│ Rolla Music                        [+] 🔍  ⋮     │  OneUiTopBar (+ only on the Playlists tab)
│ vourites  Playlists   Tracks   Albums  Artists   │  OneUiTabRow (selected centered)
│ ╭──────── ContentPanel (edge to edge) ────────╮  │
│ │  HorizontalPager: one page per HomeTab      │  │
│ │  (each page: SortHeader + list + A–Z rail)  │  │
│ ╰──────────────────────────────────────────────╯ │
│ ╭── mini-player overlay (when a song is set) ──╮ │
└─────────────────────────────────────────────────┘
```

- `enum class HomeTab(val title: String) { FAVOURITES("Favourites"), PLAYLISTS("Playlists"), TRACKS("Tracks"),
  ALBUMS("Albums"), ARTISTS("Artists"), FOLDERS("Folders") }`. The initial page is `TRACKS`.
- `rememberPagerState(initialPage = TRACKS.ordinal)` saves itself, so the selected tab survives rotation, process death and
  returning from a pushed screen. Pages lay out lazily, with no pre-composition beyond the viewport.
- Each pager page puts a feature tab composable inside a `ContentPanel`:
  - `:feature:playlists`: `FavouritesTab(...)`, `PlaylistsTab(...)`
  - `:feature:library`: `TracksTab(...)`, `AlbumsTab(...)`, `ArtistsTab(...)`, `FoldersTab(...)`

  Each tab gets its own `hiltViewModel()`, takes navigation callbacks as lambdas, and takes the bottom content padding from §7.3.
- **Header actions:**
  - `+` is visible only while the Playlists page is settled. It fades and opens the existing new-playlist dialog. Hosting that dialog moves into `PlaylistsTab` through a hoisted `showCreateDialog` state.
  - Search opens `Search()`.
  - ⋮ opens a dropdown with "Settings".
- **Selection mode.**
  - A `SongSelectionState` (`:core:ui`, `rememberSaveable`-backed, the same derivedStateOf-per-row pattern as today) is created in `HomeScreen` and passed to `TracksTab`.
  - While a selection is active, the header becomes the existing selection bar ("N selected", close, Edit tags), back clears the selection, and `userScrollEnabled = false` on the pager.
- **Permission gate.** `MediaPermissionGate` wraps the whole pager area. `onGranted` triggers the existing library sync, the same call `LibraryRoute` makes today.
  - (Amended 2026-10-21, Phase 6b ruling 8.) The gate's status lives in a `MediaPermissionState` (`rememberMediaPermissionState()`), which `HomeRoute` creates and passes to `MediaPermissionGate(state, onGranted, …)`. `HomeScreen` takes `accessGranted`: while access is denied, the + is hidden, the selection bar and its back handling are off, and a selection is cleared, so no header control acts on rows the gate hides.
  - The prompt sits in a `ContentPanel`: a large `ArtworkPlaceholder` (`featureCardSize`, `featureCard` shape), the message in `bodyLarge` `onSurface`, and a filled `OneUiPillButton` ("Allow access", "Grant access" or "Open Settings"). Its copy names the app "Rolla Music".

### 7.3 Mini-player as an overlay

- The outer `Scaffold`'s `bottomBar` goes away. `RollaNavHost` becomes a `Box`: the `NavHost` fills it, and the mini-player is aligned
  to the bottom with `navigationBarsPadding()`, keeping the same `AnimatedVisibility` slide and fade.
- `LocalMiniPlayerInset: ProvidableCompositionLocal<Dp>` lives in `:core:designsystem`. It equals the pill's measured footprint (its own margins included, the navigation bar excluded), reported by the
  host through `onSizeChanged`, while the pill is visible, and 0 dp while it is hidden or the IME is visible. Measuring keeps it right when
  Phase 3 resizes the pill to `miniPlayerHeight`. Every scrollable list adds `LocalMiniPlayerInset.current` plus the navigation-bar inset as bottom
  `contentPadding`, so content scrolls *under* the pill and the last item can still scroll fully into view.
  (Amended 2026-10-21, Phase 6b ruling 9.) This is the only mechanism: there is no destination wrapper that pads by the pill (the
  former `PushedScreen` is deleted). Every screen that shows the pill pads its own scrollable content with `homeListBottomPadding()`,
  including Search and Home's permission prompt; screens that hide the pill need no pill padding.
- **Visibility.** The pill shows on Home, Search, AlbumDetail, ArtistDetail, PlaylistDetail, SmartPlaylist and FolderDetail. It is hidden on
  Now Playing, Equaliser, Settings, About, Licenses, Privacy, TagEditor and BatchTagEditor (the screenshots of EQ and Settings show no pill).
- The shared-element artwork transition between the mini-player and Now Playing must keep working. Both stay inside the same `SharedTransitionLayout`.

### 7.4 Insets

- Home: the header sits below the status bar (`statusBarsPadding`). (Amended in Phase 7, ruling P22.) The panel ends at the navigation
  bar's top (the pager takes the bottom `navigationBars` inset), so the black background shows behind the bar, as on the reference.
  Inside it `LocalNavigationBarPadded` is true, so `homeListBottomPadding()` is the pill alone; the pill's own position is unchanged.
- Pushed screens: `OneUiDetailTopBar` owns the status-bar inset.
- The "single owner" rule from the edge-to-edge work stays: no screen consumes the same inset twice.

## 8. Screens

All values come from §5 tokens and §6 components. "Row" means `SongListItem` and its siblings, restyled.

### 8.1 Shared list rows (`:core:ui`)

- **`SongListItem`:**
  - Layout: row height `listRowHeight`, a 48 dp `small`-shape thumbnail at `listThumbStart` (`ArtworkPlaceholder` when there is no art), and text starting at `listTextStart`.
  - Text: `songTitle` and `artistName`, one line each, ellipsized.
  - Trailing: a gray ⋮ (`RollaIcons.More`, `onSurfaceVariant`, 48 dp target).
  - Divider: an `InsetDivider` from `listTextStart` to the rail, between rows only: a list's last row has none
    (`showDivider = false`; Phase 7 calibration). The same holds for every row below that draws a divider.
  - The selected-state highlight and track-number mode keep working.
- **`PlaylistRow`:** a `singleLineRowHeight` row with a thumbnail, `songTitle` name, and a trailing count "N tracks" (`rowTrailing`).
- **`AlbumRow` / `ArtistRow`:** restyled to the same anatomy. `ArtistRow` uses a circular 48 dp avatar and the subtitle
  "N albums, M tracks".
- **`FeatureCard`** (new): a 143 dp `featureCard`-shape box (art, a 2×2 collage, or an `artworkPlaceholder` placeholder with a
  `featureCardGlyph` note; Phase 7 ruling P13), then the centered `featureCardLabel` and `featureCardCount`.
- **`AlbumCard`:** used by the Albums grid. A square `featureCard`-shape art box, then a left-aligned `featureCardLabel` title (one
  line) and a `featureCardCount` artist (one line).
- **`FolderRow`** (new): a 48 dp thumbnail showing the first song's art (or a placeholder) with a `FolderBadge` in the bottom-end corner,
  the folder name as `songTitle`, and the path as `artistName` ("/Internal storage/Music"). The badge is a white outline over a black fill,
  inset `folderBadgeInset` from the thumbnail's bottom-end corner (amended 2026-10-12, Phase 4b ruling 5).

### 8.2 Tabs

| Tab | Content |
|---|---|
| Tracks | `SortHeader("Name")` with Shuffle and Play `CircleIconButton`s (shuffle-all / play-all, real, §12). All songs sorted by title. Rows, A–Z rail. Long-press selection and the options sheet (Add to playlist, Edit tags) are kept. |
| Favourites | Same as Tracks, over favourite songs. Empty state: "No favourite tracks yet". |
| Playlists | `SortHeader("Name")` with no buttons. A `LazyRow` of `FeatureCard`s: Recently added · Most played · Recently played · Favourite tracks (the "Favourites" label is renamed to match). Then user `PlaylistRow`s and the A–Z rail. Empty user list: "No playlists yet. Tap + to create one." |
| Albums | `SortHeader("Name")`. A 2-column `LazyVerticalGrid` of `AlbumCard`s with gap `featureCardGap`. Tap opens `AlbumDetail`. No A–Z rail. |
| Artists | `SortHeader("Name")`. `ArtistRow`s and the A–Z rail. Tap opens `ArtistDetail(artistName)`. |
| Folders | `SortHeader("Name")`. `FolderRow`s and the A–Z rail. Tap opens `FolderDetail(path)`. |

Scanning and empty states render inside the panel in `emptyState` style.

### 8.3 Mini-player

- **Container:** a `miniPlayerContainer` pill, `miniPlayerHeight` tall, with `miniPlayerSideMargin` on each side.
- **Content, left to right:**
  - A 38 dp circular art at `miniPlayerArtStart` (`miniPlayerArtPlaceholder` with a `miniPlayerArtGlyph` note in a
    `RollaDimens.miniPlayerArtGlyph` box when there is no art or it fails to load; Phase 7 ruling P19).
  - Title in `miniPlayerTitle` with a marquee (`Modifier.basicMarquee`, off under reduced motion), and the artist in `miniPlayerSubtitle` (white).
  - Transport, each a 48 dp target: solid `SkipPrevious`, `Play`/`Pause`, `SkipNext`, and line `Queue`, which opens the queue sheet (§11).
    `Play`/`Pause` and `Queue` draw in a `miniTransportCompactIcon` box, the others in `iconSize` (Phase 7 calibration).
- **Behavior kept:** body tap opens Now Playing, plus the semantics merging and the shared-element artwork.

### 8.4 Now Playing

- **Background:** `Modifier.nowPlayingBackground(...)` over the full screen.
- **Top bar:** `ChevronDown` (collapse) on the left. On the right: `Volume` (opens the system volume panel, §12), `EqualizerBars` (opens Equaliser) and ⋮
  (a menu: Edit tags · Go to album · Go to artist · Settings, §12).
- **Artwork:** `npArtSize`, `extraLarge` shape, centered, with the shared-element source/target kept. `ArtworkPlaceholder(large = true)`
  with an `npArtGlyph` note when there is no art. Its top sits `npArtTopGap` below the top of the window content, below the status
  bar (Phase 7 calibration).
- **Text:** title in `nowPlayingTitle`, centered, one line with a marquee; artist in `nowPlayingArtist`, centered, white.
- **Action row:** spread to the edges, its end 48 dp boxes `npControlEdgeInset` from the screen edges (Phase 7 calibration). `Queue` (opens the sheet), `Heart`/`HeartFilled` (favorite toggle; `accentText` is not used, the filled heart stays white) and `Add` (add to playlist), in `npActionGlyph` boxes.
- **Seekbar:** a custom thin bar. Track `npSeekThickness` (`seekTrackActive` / `seekTrackInactive`), a white circular thumb `npSeekThumb`, and the same drag/seek
  semantics as today (position ticks scoped to the seekbar only). The track runs from `npSeekInset` to `npSeekInset` from the end and the thumb centre
  travels all of it (Phase 7 calibration). Time labels go below at both ends in `metadata` white, starting and ending `npSeekInset` from the edges.
- **Transport row:** not spaced evenly (Phase 7 calibration): shuffle's and repeat's 48 dp boxes sit `npControlEdgeInset` from the edges, previous and
  next are centred `npTransportInnerCentre` from the nearer edge, and play is centred. On a screen too narrow for that without overlap, the five
  spread evenly. The glyph boxes are `npTransportGlyph`.
  - `Shuffle`: `onSurface` when off (as in the reference, which shows the default playback state), `accentText` when on, with
    `stateDescription` "Shuffle on" or "Shuffle off".
  - `SkipPrevious` (solid).
  - A bare **`Play`/`Pause` glyph** at `npPlayGlyph`, with no circle and a 64 dp target.
  - `SkipNext`.
  - Repeat: `PlayOrder` / `Repeat` / `RepeatOne` for OFF / ALL / ONE.
- **Accessibility kept:** play/pause semantics, state descriptions for shuffle and repeat, and reduced-motion handling.

### 8.5 Equaliser

- **Top bar:** `OneUiDetailTopBar("Equaliser")`. The UI copy uses British spelling to match the example. Code names stay `Equalizer*`.
- **Enable card:** a small `surfaceContainer` card (`large`, inset `settingsCardInset`) with a toggleable row: "Equaliser" plus a `OneUiSwitch`.
- **Slider card:** an edge-to-edge `surfaceContainer` card with `large` corners.
  - Faint `eqGridLine` horizontals every `eqGridPitch` across the slider area.
  - Nine `EqVerticalSlider`s, one pitch wide each: the first and last column centres sit `eqColumnEdgeInset` from the screen edges, pitch
    = (width − 2 × `eqColumnEdgeInset`) / 8, never below `eqColumnPitch` (Phase 7 ruling P12). Each slider draws the full `eqSliderLength`
    track (it is `eqSliderLength` + `eqThumbDiameter` tall), and its thumb travels all of it.
  - `eqValue` labels above each slider (dB with no unit; "0", "+3", "-2"), in `labelSecondary`; the track's top sits
    `eqValueLabelTrackGap` below their baseline (Phase 7 ruling P20).
  - `eqFrequency` labels below: **40 · 80 · 160 · 315 · 630 · 1.25k · 2.5k · 5k · 10k**, in `labelSecondary`. These are the app's real bands; only the "Hz" suffix is dropped.
    The card ends `eqCardBottomPadding` below their baseline (Phase 7 calibration).
  - The gains-driven response curve stays, drawn inside the card behind the sliders. Its stroke is `primary` at 35 % alpha, it is visible only while
    a slider is being dragged, and it fades in and out (reduced-motion: no fade).
  - When the EQ is disabled, sliders and chips render at 38 % alpha and are not interactive.
- **Preset grid:** a 2-column grid of `PillChip`s (columns `chipGap` apart; rows `chipRowLayoutGap` apart, because each chip
  occupies a 48 dp touch height, which gives the measured `chipRowGap` (14 dp) visually; inset `chipGridStart`) in built-in order: Balanced, Bass boost, Smooth, Dynamic,
  Clear, Treble boost, Custom, then any saved user presets.
- **Below the grid:** a `caption` in `eqCaption` with the preset description, starting `eqCaptionStart` from the screen edge (Phase 7
  calibration), then a `TextButton("Save as preset")` in `accentText`, which keeps the existing dialog.

### 8.6 Settings

- **Top bar:** `OneUiDetailTopBar("Rolla Music settings")`.
- **Layout:** `sectionHeader` labels (aligned with row text, `settingsCardInset + settingsRowPadding` from the screen edge) above cards
  (`surfaceContainer`, `large`, inset `settingsCardInset`).
- **Rows:**
  - Text: `settingTitle` labels, with the value below in `settingValue` (blue) for value rows, or `settingSubtitle` (gray) for sub-labels.
  - Controls: toggle rows end with a `OneUiSwitch`, `settingsTrailingEnd` from the card's end. Slider rows show the label, a centered blue value
    ("1.0x") and a `OneUiSlider` whose track runs `settingsSliderInset` inside the card at both ends (Phase 7 calibration).
  - Dividers: `InsetDivider` with `settingsDividerInset` on both sides between rows.
  - Navigation rows: no trailing chevron. One UI shows none in the reference; the whole row is clickable.
- **Content:** the existing sections and rows only (Appearance · Playback · Library · Privacy · About), with the same behavior.
- About, Licenses and Privacy use the same bar and card language.

### 8.7 Other screens (no reference screenshot)

All of these use `OneUiDetailTopBar`, `ContentPanel` or settings-style cards, the new rows, and `RollaIcons`:

- **Search:** the field sits in a `surfaceContainerHigh` pill with a `Search` glyph and `ChevronBack`. Results use section headers and the new rows inside a panel. Recent searches become rows with a `Close` glyph. (Amended 2026-10-21, Phase 6b rulings 3–5.)
  - **Layout:** no Scaffold. A search bar (`statusBarsPadding`, `headerHeight`: a `ChevronBack` "Navigate up" button, then `OneUiSearchField`), `panelTopGap`, then a `ContentPanel`. The screen pads by the keyboard minus the navigation bar (`WindowInsets.ime.exclude(navigationBars)`), and every list pads by `homeListBottomPadding()`, so the last row clears the pill with the keyboard closed and sits on the keyboard with it open. Search is not wrapped in anything that pads by the pill.
  - **Results:** "Tracks", "Albums" and "Artists" headers (`sectionHeader`, `singleLineRowHeight`). A track tap plays the results list from that track. A track's ⋮ opens `SongOptionsHost` (Add to playlist, Edit tags). The sheet tracks the results only in the Results and Empty states, so a reload after returning from the background (Loading) never closes it.
  - **Loading** renders nothing.
  - **Recents:** a "Recent searches" header with a "Clear" text button, then one `singleLineRowHeight` row per query (a `Search` glyph, the query, and a `Close` button "Remove <query> from recent searches", which removes that exact query only).
- **AlbumDetail / ArtistDetail / PlaylistDetail / SmartPlaylist / FolderDetail** (anatomy amended 2026-10-18, Phase 6a rulings 5, 6 and 10):
  - **Top bar:** `OneUiDetailTopBar(title)`. PlaylistDetail adds a ⋮ with Rename and "Delete playlist" on user playlists only; Delete asks first, in a `OneUiDialog` whose "Delete" is destructive.
  - **Panel:** `ContentPanel` holding a `LazyColumn` whose bottom `contentPadding` is `homeListBottomPadding()`. These routes pad their own lists for the mini-player. (Phase 6b deleted the old `PushedScreen` wrapper: every screen that shows the pill pads its own list, and the screens that hide it need no padding.)
  - **Hero:** AlbumDetail and ArtistDetail start the list with `DetailArtworkHeader` (`detailArtworkSize` artwork, the large placeholder when there is none, circular with a `Person` glyph for an artist, and one subtitle line), then `SortHeader`, then the tracks; all scroll together. PlaylistDetail has no artwork, and its `SortHeader` stays fixed above the list because drag-reorder indexes list items directly.
  - **Sort labels** are static and describe the real order: Album "Track number"; Artist "Album"; user playlist "Custom order"; smart playlists Recently added "Date added", Most played "Play count", Recently played "Last played", Favourite tracks "Name".
  - **Controls:** Shuffle and Play `CircleIconButton`s in the `SortHeader`, disabled while the list is empty.
  - **Loading:** the panel body renders nothing while loading (no spinner flash). AlbumDetail, ArtistDetail and PlaylistDetail also hide the sort header; FolderDetail keeps it, disabled (Phase 7 aligns them). A missing album or artist says "Album not available" / "Artist not available".
  - **Rows:** every row's ⋮ opens the shared options sheet (`SongOptionsHost`): Add to playlist, Edit tags, and, for user playlists only, the destructive "Remove from playlist". The sheet is the deliberate step, so Remove has no extra confirm.
  - ArtistDetail keeps its horizontal `AlbumCard` strip under an "Albums" heading, each card subtitled with its track count.
  - PlaylistDetail keeps drag-reorder and the accessibility move actions.
  - **The options sheet closes when its track leaves the list** (for example a removal, or the album disappearing after a rescan): every caller passes `currentSongs`, the list its rows render.
- **TagEditor / BatchTagEditor:** fields sit on `surfaceContainer` cards, as `OneUiTextField`s (container `surfaceContainerHigh`, no outline, 16 dp radius; they replaced M3 `OutlinedTextField`). Buttons are `primary` pills, and the per-field apply toggles use `OneUiSwitch`. (Amended 2026-10-21, Phase 6b ruling 6.)
  - Top bar `OneUiDetailTopBar("Edit tags")`, or "Edit N tracks" for a batch. Cards inset `settingsCardInset`, `settingsSectionGap` apart.
  - The single editor's header card: the artwork at `detailArtworkSize` (`extraLarge`, the large placeholder), a tonal "Change artwork" pill, then title and artist.
  - Fields are `OneUiTextField`s; Year and Track number errors show as `destructiveText` supporting text.
  - Cancel is a tonal pill and Save a filled pill, both `weight(1f)`; Save shows a progress ring while saving ("Saving").
  - Batch rows: the field, then an `OneUiSwitch` ("Apply <label> to every selected track"); a switched-off field is disabled and keeps its value.
- **Sheets** (song options, add-to-playlist, queue): `OneUiBottomSheet` (§6), with `SheetActionRow`s for actions. The add-to-playlist sheet is titled "Add to playlist" and starts with a "New playlist" `SheetActionRow` (`Add` glyph, no ellipsis) and an `InsetDivider`, then `PlaylistRow`s that reserve no rail space (amended 2026-10-18, Phase 6a ruling 11). The sheet's window turns off navigation-bar contrast enforcement and sets both bars' icon colours from the app's resolved theme, so on 3-button navigation the sheet and its scrim run behind the nav buttons instead of a white strip (amended 2026-10-21, Phase 6a device fix F1). The queue sheet opens at full height (`skipPartiallyExpanded`, user decision 2026-10-21); the other sheets keep the half-height start.
- **Dialogs** (new playlist, rename, delete playlist, save preset, theme picker): `OneUiDialog` with `OneUiTextButton`s and, for names, `OneUiTextField`. Destructive confirms use `destructiveText` (amended 2026-10-18, Phase 6a rulings 2 and P2).
- **Menus** (Home ⋮, Now Playing ⋮, playlist ⋮): `OneUiDropdownMenu` with `OneUiMenuItem`s.

## 9. Data layer

### 9.0 Library order (added 2026-10-17, Phase 5 rulings 1, 3 and 4)

Every Home list (Tracks, Favourites, Playlists, Albums, Artists, Folders) is ordered by its display name, in this order:

1. **Section first.** The section comes from `:core:common`'s `indexLetter(name)`: the first character after leading
   whitespace, diacritics stripped (NFD) and uppercased; `A`–`Z` give their letter and anything else gives `#`. `#` sorts
   first, then A–Z, so each rail section (§10) is one contiguous run.
2. **Then collation.** `Collator.getInstance(Locale.ROOT)` at `PRIMARY` strength: base letters only, so case and accents
   neither split nor reorder a section ("Émile" sorts between "Emil" and "Emma").
3. **Then an exact tie-break per list:**
   - songs: the title, then the id;
   - playlists: the name, then the id;
   - albums: the title, then the id;
   - artists: the name;
   - folders: the path in library order, then the exact path.

**Where the sort runs.** The repositories re-sort in Kotlin (`sortedByLibraryName`), after `distinctUntilChanged()` and on
`@CoreDataDefaultDispatcher` (`Dispatchers.Default`), because Room's flows emit on the collector's main thread. The DAOs'
`COLLATE NOCASE` orders below remain a deterministic pre-order. Android's SQLite `UNICODE`/`LOCALIZED` collations were
rejected: Room's verifier doesn't know them, and their order doesn't group by the rail's letters.

**Costs.**
- Names in `#` (digits, punctuation, non-Latin scripts, letters with no decomposition such as "Ø") sit before A.
- Locale-specific alphabets are not followed.

### 9.1 Albums

- Add `AlbumDao.observeAlbums(): Flow<List<AlbumRow>>`. It groups `songs` by `album_id` and orders by `album COLLATE NOCASE`. Artwork comes from the
  existing album artwork URI. It maps to the existing `Album` model.
- Add `AlbumRepository.observeAlbums()`.
- No schema change.

### 9.2 Artists

- Add `ArtistDao.observeArtists()`. It groups by `artist`, returns `COUNT(DISTINCT album_id)` and `COUNT(*)`, and takes one representative
  `artwork_uri` (the artist's alphabetically first album). It orders by `artist COLLATE NOCASE`.
- Add `ArtistRepository.observeArtists()`.
- **Model:** add `val artworkUri: String = ""` to `Artist` (and update `model-vocabulary.md`). Artist identity stays the **name** (routing uses
  `ArtistDetail(artistName)`). The synthetic FNV id is display-only, and lists key artists by name, because a hash
  collision would crash a list (amended 2026-10-12, Phase 4a ruling 12).
- **The artist's albums** (`ArtistRepository.observeArtistAlbums`, the ArtistDetail strip) are in library order (§9.0) by title, ties broken by album id, sorted on `@CoreDataDefaultDispatcher` like the Home lists (amended 2026-10-18, Phase 6a ruling 8).

### 9.3 Favourites

- Reuse the existing `is_favorite = 1` query, through a new `SongRepository.observeFavouriteSongs()` if one doesn't already exist.

### 9.4 Folders

- **Schema:** Room **v3 → v4**. `Migration3To4` runs `ALTER TABLE songs ADD COLUMN folder_path TEXT DEFAULT NULL`.
  - `NULL` means *unknown, not yet scanned*.
  - `''` means the volume root.
  - Any other value is a path relative to the volume root, using `/` separators with no leading or trailing slash (`Music`, `Music/Chill`).
  - Export schema `4.json`. Add a `MigrationTestHelper` test that covers 3→4 (data preserved, column present and `NULL`).
- **Entity:** `SongEntity.folderPath: String?`. The domain `Song` is **unchanged**.
- **Scanner:**
  - **Columns:** `MediaStoreColumns` adds `RELATIVE_PATH` on API 29+ and `DATA` on API 24–28.
  - **Parsing:** pure functions in `FolderPaths.kt` (`:core:data`), unit-tested with real-world inputs:
    - `fromRelativePath(String?)`: trims the trailing `/`. Null input gives `''`.
    - `fromDataPath(String?)`: strips the volume prefix (`/storage/emulated/<n>/`, `/storage/self/primary/`, `/storage/<UUID>/`,
      `/sdcard/`, `/mnt/sdcard/`), drops the filename and trims slashes. Null or unparseable input gives `''`. (The `self/primary`
      and `/mnt/sdcard` prefixes were added on 2026-10-12, Phase 4b ruling 16.)
  - **Mapping:** `ScannedSong` carries `folderPath`, and `toEntity` writes it.
- **Backfill:** in `LibraryIndexer.sync()` a row is stale when it is new, when `dateModified` changed, **or when its stored
  `folderPath` differs from the scanned one**. That covers the NULL left by the migration, so the first sync after upgrading fills
  every row once, and also a file moved to another folder without its mtime changing. Root-level songs store and scan `''`, so they are
  not re-written forever. `syncSongs(ids)` (the tag-editor path) also writes the folder path. (Amended 2026-10-12, Phase 4b ruling 3;
  the original rule was `existing.folderPath == null`.)
- **Queries** live in a new `FolderDao`, not `SongDao`, which is at detekt's interface limit (amended 2026-10-12, Phase 4b ruling 1):
  - `FolderDao.observeFolders()` groups by the exact `folder_path` where it is not null, and returns the path, song count and
    artwork of the alphabetically first song. Ordered by path, case-insensitive, then exactly.
  - `FolderDao.observeSongsInFolder(path)` returns the songs directly in that folder, by `title COLLATE NOCASE` (Phase 4b ruling 10).
- **Model:** add `data class Folder(val path: String, val name: String, val songCount: Int, val artworkUri: String)` to `:core:model`. `name` is the last
  path segment, or "Internal storage" for `''`.
- **Repository:** add `FolderRepository` (`observeFolders`, `observeFolderSongs`) in `:core:data`, bound in `DataModule`.
  `observeFolders` sorts by the display name, then by the path, in the library order of §9.0, then by the exact path. It sorts by
  name because the header reads "Name" and §10's rail sections come from the displayed names (amended 2026-10-12, Phase 4b ruling 2;
  the order itself amended 2026-10-17, Phase 5 ruling 4).
- **Display path:** `"/Internal storage" + (if (path.isEmpty()) "" else "/$path")`.
- **Known limitation:** the same relative path on two volumes merges into one folder. This is documented, not fixed.

## 10. A–Z fast-scroll rail

- **Sections:**
  - `FastScrollSection(label: String, firstIndex: Int, populated: Boolean)`, built by a pure `buildFastScrollSections(keys: List<String>)`
    (`populated` added 2026-10-17, Phase 5 ruling 6).
  - **Keys:** each item's display name through `:core:common`'s `indexLetter` (leading whitespace skipped, the first character's
    diacritics stripped, uppercased). `A`–`Z` maps to its letter; anything else maps to `#`. The list must be in §9.0's library
    order, `#` first, so every section is one run. `buildFastScrollSections` binary-searches each label's first row and relies on
    that order (Phase 5 final review, performance audit F1).
  - **Labels:** "#" plus A–Z. Every letter is shown, even with no items. A letter with no items targets the next populated section, or the previous one at the end.
- **Fitting:** a letter needs `fastScrollLetterSlot` (16 dp) of rail height, or the `fastScrollLetter` line height at the current
  font scale if that is taller (Phase 5 ruling 10). When fewer than 27 slots fit, the rail shows every k-th label, where k is the
  smallest value that fits. Every label keeps an equal slot of the rail's height, so a shown letter sits where a tap selects it, and
  dropped letters are still reachable by drag. A shown letter is measured at its natural height and is never clipped to its slot.
  The first and last shown labels are clamped inside the rail's pill, so "#" and "Z" never overhang its ends (Phase 7 Task 6).
  This matches the condensed Playlists rail in the reference.
- **Extent:** the rail runs from the top of the list (below the sort header) to `homeListBottomPadding()` above the bottom, ending
  at the pill (Phase 5 ruling 8; Phase 7 calibrates against the reference's ≈15 dp gap). On Playlists it starts below the
  feature-card row (its measured height, saved across restores), so it does not cover the cards. A top inset is capped so the rail
  keeps `fastScrollMinRailHeight`. The cap never goes below 0 dp, so a container shorter than `railBottomPadding +
  fastScrollMinRailHeight` keeps a shorter rail instead of failing (amended 2026-10-17, Phase 5). On Playlists, when the space
  below the card row (`listHeight − railTopPadding − railBottomPadding`) is under `fastScrollMinRailHeight`, the rail is hidden
  instead of overlapping the cards (Phase 7 Task 6; this replaces the Phase 5 overlap in landscape).
- **Interaction:** tap or vertical drag on the rail calls `listState.scrollToItem(section.firstIndex)` (plus the header offset). A
  `HapticFeedbackType.TextHandleMove` tick fires on each section change. No bubble. Tap and drag are separate detectors, so a
  horizontal swipe that starts on the rail still pages the Home pager (Phase 5 ruling 11). A drag selects the letter under the
  finger's down point first, not the point where the touch slop was crossed (Phase 7 Task 6). Each new tap or drag counts as a
  change.
- **Accessibility:** the rail is one semantics node, "Fast scroll, letter index", with custom actions per populated section (for example "Jump to M")
  and `traversalIndex` after the list. TalkBack users can ignore it.
- **Where it appears:** Tracks, Favourites, Playlists (user rows only), Artists and Folders. It is hidden when the list fits on one screen.
- The list reserves `fastScrollWidth + fastScrollEnd` on the end side so dividers stop at the rail, as in the reference.

## 11. Queue

- **`:core:media`:**
  - `data class QueueItem(val index: Int, val mediaId: String, val title: String, val artist: String, val artworkUri: String)`.
  - `data class QueueState(val items: List<QueueItem>, val currentIndex: Int)`. The `items` are in **playback order**: when shuffle is on, the timeline is
    walked with `getFirstWindowIndex`/`getNextWindowIndex(shuffleModeEnabled = true)`.
  - `PlaybackController.queue: StateFlow<QueueState>` is updated from `onTimelineChanged`, `onMediaItemTransition` and
    `onShuffleModeEnabledChanged` on the main thread.
  - `PlaybackController.skipToQueueIndex(index)` calls `seekToDefaultPosition(index)`.
  - The timeline-to-`QueueState` mapping is a pure function with unit tests (shuffle on and off, empty, single item).
- **`:feature:player`:** `QueueSheet` (a `ModalBottomSheet`).
  - Title "Queue" (`sectionHeader`).
  - A `LazyColumn` of rows with a 48 dp thumbnail, title and artist. The current item's title is in `accentText`, with a small `EqualizerBars` glyph.
  - Tap jumps to the item and keeps the sheet open.
  - On open, it scrolls to the current item.
  - It opens from the mini-player's `Queue` button and Now Playing's `Queue` action.

## 12. Dead controls fixed

| Control | Today | New behavior |
|---|---|---|
| Tracks/Favourites/detail **Shuffle** | `onClick = {}` | `PlaybackController.setShuffle(ON)`, then `playAll(songs)` from a random start index |
| Tracks/Favourites/detail **Play** | `onClick = {}` | `setShuffle(OFF)`, then `playAll(songs, 0)` |
| Mini-player **Queue** | `remember { {} }` | Opens the `QueueSheet` |
| Now Playing **Queue** | `onClick = {}` | Opens the `QueueSheet` |
| Now Playing **Volume** | `onClick = {}` | `AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_SAME, FLAG_SHOW_UI)`, which shows the system volume panel |
| Now Playing **⋮** | `onClick = {}` | Menu: Edit tags → `TagEditor(songId)`, Go to album → `AlbumDetail`, Go to artist → `ArtistDetail`, Settings |

## 13. Widget (`:feature:widget`)

(Amended 2026-10-22, Phase 6c.) The widget's sizes are the `RollaDimens.widget*` tokens (§5.4). Its colours are the
widget's own palette, kept twice because Glance's colour factory and the drawables read it differently: as resources in
`res/values/colors.xml` and as constants in `MusicWidgetTheme.kt`. `WidgetPaletteTest` keeps the two in step. The day and
night `ColorProvider`s use the same scheme.

- **Card:**
  - Color: pure black (`#000000` in both day and night `ColorProvider`s). The widget stays dark by design, as today.
  - Corner radius: 24 dp, the same as the launcher's system widget radius on the Motorola edge 70. The card's background is a
    rounded-rectangle drawable on every API, and `cornerRadius` also clips the card on API 31+.
  - Tapping the card outside the controls opens the app ("Open Rolla Music").
- **Layout:**
  - A 69 dp rounded (`widgetArtRadius`, 15 dp since the Phase 7 calibration; was 12 dp) artwork box on the left (`#363636` placeholder with a white note). (Amended 2026-10-22, Phase 6c
    ruling 6.) The box's background is a rounded drawable on every API, so the placeholder is rounded everywhere (the
    placeholder was device-checked on the Motorola edge 70, API 36). By design a real artwork bitmap is clipped round by
    `cornerRadius` on API 31+ only and drawn square below API 31. Neither was checked on a device (no track in the test
    queue carried artwork); `MusicWidgetContentTest` covers only that a bitmap replaces the placeholder.
  - A column on the right:
    - Title (16 sp Bold, `#FCFCFE`, one line) and artist (13 sp, `#B0B0B2`, one line).
    - The transport row: prev · −15 · play/pause · +15 · next, as white line or solid vector drawables mirroring
      `RollaIcons` (Glance needs XML drawables in `:feature:widget` resources; the ±15 glyphs are widget-only line icons,
      §5.5). Each control is one clickable cell that carries its description: an equal fifth of the column's width and
      `minTouchTarget` (48 dp) tall, with a 28 dp glyph box (`widgetControlGlyph`) centred in it.
    - A 3 dp progress bar under the transport row: `#2F6FF0` on `#646466`. Below API 31, Glance ignores the progress
      tint, so the platform default colours render.
  - (Amended 2026-10-23, Phase 6c rulings 3, P12 and P14.) The layout has two vertical modes, because a launcher can report
    a smaller `LocalSize` height than it draws: the Motorola edge 70 reported about 167 dp for a 211.3 dp two-row card, and
    at most 89.6 dp for the 97.7 dp one-row card. Centring needs height the launcher is known to draw, so:
    - **Centred** when the reported height is at least `contentNominal + 2 × 4.51 dp` (98.58 dp at font scale 1.0): the row
      and the text column wrap their height and the card centres them, with no padding and no bar inset. Device-checked
      on 2026-10-27 on the Motorola edge 70 at two rows (374.7 × 211.3 dp): the artwork is centred in the card (centre
      508 px against the card's 508.5 px), the text, controls and bar are centred within 2.5 dp of the artwork's centre,
      and the bar sits 60.7 dp above the bottom.
    - **Filled** otherwise (at one row on the Motorola, unchanged on 2026-10-27): the row fills the card the launcher
      draws, and the padding below is computed from the reported height. The controls row and the bar are measured
      first, and the title and artist take the height they
      leave, bottom-aligned, so a large font cuts the title or artist, never a control (`WidgetLayoutTest`; a large font
      was not checked on the device). The card's top and bottom padding is `max(0, (height − contentNominal) / 2)`, which
      is under 4.51 dp in this mode. The text column also gets `barBottomInset = max(0, 4.51 dp − padding)` (ruling P12),
      so the bar's bottom sits at least 4.51 dp above the card's bottom. 4.51 dp is the corner clearance
      `r − √(r² − (r − p)²)`, with `r` = 24 dp and `p` = 10 dp the smaller card padding: where the corner arc rises at the
      bar's outer end. The inset pads the text column only, so the artwork stays centred. At one row and at the narrowest
      width the Motorola showed the whole bar inside the corners (bar 4.33 dp above the card's bottom; at most 1 px
      shaved by rounding). Below API 31 the bar's square end can draw past the rounded background (not checked on a
      device). The controls and the bar stay whole while the height is at least 48 + 3 + 4.51 ≈ 55.5 dp; `minResizeHeight`
      is 70 dp.
    - `contentNominal = max(widgetArt, textNominal + minTouchTarget + widgetProgressHeight)` and
      `textNominal = (widgetTitleSize + widgetArtistSize) × 1.33 × fontScale`. The 1.33 factor estimates the platform's
      default line height for these sizes.
- **Track colour.** (Amended 2026-10-22, Phase 6c ruling 1.) The track is `#646466` (the app's dark `sliderInactiveTrack`),
  not the reference's `#333333`. On the black card `#333333` reaches only 1.66:1, under the 3:1 non-text floor that §5.1
  applies to slider tracks and that the 2026-07-15 widget audit applied to this track. `#646466` reaches 3.56:1, and the
  `#2F6FF0` fill 4.65:1. The fill against the track is 1.31:1, the same pairing the app's sliders use (`primary` on
  `sliderInactiveTrack`). In the widget's Glance colour scheme, `surfaceVariant` and `outline` both map to `#646466`
  (ruling P4).
- **Width.** (Amended 2026-10-22, Phase 6c ruling 2.) Every control cell must be at least 48 dp wide. With the artwork
  that needs a card of at least 10 + 69 + 10 + 5 × 48 + 10 = 339 dp; below 339 dp the artwork box is not drawn and the
  column takes the full width. Without the artwork the five cells need 10 + 5 × 48 + 10 = 260 dp, so
  `music_widget_info.xml` sets `minWidth` and `minResizeWidth` to 260 dp. At the reference's own 325 dp card the cells
  would be 45.3 dp wide, so at that width the 48 dp rule wins over the reference look.
- **Height.** (Amended 2026-10-23, Phase 6c rulings T0 and T0c, measured on the Motorola edge 70.) The launcher pads a
  widget by 8 dp on every side, and one row leaves about 97.7 dp inside that padding (read in Task 0 from another app's
  one-row widget on the same grid). So `music_widget_info.xml` sets `targetCellHeight="1"` and `minHeight` to 97 dp.
  Observed on that launcher: with `minResizeHeight` 97 dp the user could not resize the widget to one row, and with 70 dp
  they could. Its DeviceProfile reports a 90 dp cellHeight while it draws a 113.7 dp row, and it reports `LocalSize`
  heights below the drawn height. So `minResizeHeight` is 70 dp, the 69 dp artwork box + 1 dp. One row was confirmed on
  the Motorola (374.7 × 97.7 dp). At four columns (the target width) the widget measured about 375 dp wide, so the artwork
  shows.
- **Glyph weight (Phase 7 calibration, done).** On the Motorola the ±15 ring glyphs drew 21.3 dp tall against the
  reference's 18 dp play. Their drawables now scale their paths by 0.84 about the box centre, so they draw about 18 dp in
  the unchanged 28 dp box; `WidgetIconParityTest` pins their drawn height against `widget_ic_play`'s.
- **Copy.** The receiver's label and the widget's strings say "Rolla Music" (Phase 6c ruling 7).
- **Tests.**
  - `WidgetPaletteTest` keeps `colors.xml` and the Kotlin palette in step, and checks that the light and dark sides resolve to
    the same dark palette.
  - `WidgetContrastTest` pins the palette's contrast ratios on the card (title and glyph tint 20.49:1, artist 9.70:1,
    fill 4.65:1, track 3.56:1), the note on the placeholder (11.79:1), and `#333333` on the card at 1.66:1, under 3:1. It
    does not pin the 1.31:1 fill-on-track ratio.
  - `WidgetLayoutTest` pins the 339 dp and 260 dp widths, the padding formula and the large-font rule
    (`largeFontKeepsControlsAndBarInsideTheCard`), the bar's corner clearance in both modes (`barClearsTheCardCorner`) and
    when the centred mode applies (`centredModeOnlyWhenTheReportedHeightHoldsTheContent`). Glance's test matchers cannot
    see size modifiers or alignment, so the centred tree itself is covered by the 2026-10-27 device check, not a JVM test.
  - `MusicWidgetContentTest` (Glance unit tests on `glance-appwidget-testing` 1.1.0, a test-only dependency) pins the
    controls' order, their callbacks and the copy, including the empty state and the narrow layout.
  - `MusicWidgetInfoTest` pins the provider's `minWidth`, `minResizeWidth`, `minHeight`, `minResizeHeight`,
    `targetCellHeight`, `updatePeriodMillis` and `resizeMode`, and the receiver's label.
  - `WidgetIconParityTest` checks the previous, next, play, pause and note drawables, drawn with the platform
    `VectorDrawable`, against `RollaIcons`, and checks that the +15 ring mirrors the −15 ring with the numerals upright.
  - `WidgetPreviewTest` checks the picker preview's palette and its copies of the glyphs.
- **Unchanged:** the controls, action callbacks, update hook and artwork loader. The picker preview drawable
  (`widget_preview.xml`) is redrawn to match: a drawing in the widget palette with copies of the glyph paths, 339 × 110
  (the artwork threshold width by the pre-Task-0 `minHeight`). The default is now one row, drawn about 97.7 dp tall on the
  Motorola; the preview keeps its 110 dp proportions.

## 14. Device calibration (over adb)

**Prerequisite:** the phone that took the reference screenshots is connected with USB debugging. ADB lives at
`%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`; it is not on `PATH`.

1. Read `adb shell wm density` and `adb shell settings get system font_scale`, and record both in `oneui-measurements.md`.
2. Recompute the `RollaDimens` and `Type.kt` values from the measured px using the real density and font scale. This is a mechanical
   pass: dp = px ÷ density and sp = dp ÷ fontScale.
3. Install the debug build. Capture `adb exec-out screencap -p` for: the Tracks tab, Playlists tab, Folders tab, Now Playing, Equaliser,
   Settings (top), and the home-screen widget.
4. Run the same `measure.ps1` and `sample.ps1` probes on our captures and diff them against the reference numbers. Fix tokens or dimensions until
   geometry is within ±2 dp (±6 px at 3.0) and sampled flat colors are within ±3 per channel of the token, or exactly match the documented
   substitutes (`#2F6FF0`, `#646466`). Text glyph heights must be within ±1 sp.
5. Keep side-by-side overlay PNGs (reference | ours | 50 % blend) in `docs/design/calibration/` as evidence.

## 15. Testing and gates

**Unit tests (JVM):**

- `FastScrollIndex`: building, fitting and position mapping.
- `FolderPaths`: relative path and data-path parsing, including real Samsung and AOSP paths, root files, SD-card UUIDs and nulls.
- Queue mapping: shuffle on and off, empty, single item, current index.
- New ViewModels: `FavouritesTabViewModel`, `AlbumsTabViewModel`, `ArtistsTabViewModel`, `FoldersTabViewModel` and `FolderDetailViewModel`
  (Turbine and MockK, the project's existing style).
- `LibraryIndexer`: the folder re-scan rule (a stored `folderPath` that differs from the scanned one, NULL included), with root songs
  not rewritten on the second sync and a moved file taking its new folder (Phase 4b ruling 3).
- Shuffle-all and play-all wiring in the tab ViewModels.
- Now Playing overflow and volume actions: callbacks invoked; the volume call goes through an injectable seam.
- Every existing test the redesign touches gets updated, not deleted: the library, playlists, player, settings and equalizer suites.

**Instrumented tests (on the connected device):**

- `Migration3To4Test`.
- New DAO queries: albums, artists, folders, songs-in-folder.
- **Compose smoke suite:** rewritten for Home tabs.
  - The Tracks tab, tap a song, the mini-player, expand to Now Playing.
  - Swipe to Playlists, then `+`, then create.
  - Tap Folders, open a folder, and FolderDetail lists songs.
  - Search query, then tap a result.
  - Open the queue sheet, then tap an item.
- **Baseline-profile generator and benchmarks:** start on Home (Tracks) and keep the `song_list` test tag. The profile is
  regenerated at the end of the work.

**Gates:**

- Every phase ends with `./gradlew spotlessCheck detekt testDebugUnitTest lintDebug` green. Phases that touch Room also need the
  connected migration and DAO tests.
- The final gate adds `connectedDebugAndroidTest`, `assembleRelease` and `checkReleaseManifestNoInternet`, plus manual airplane-mode verification on the
  device: play, every tab, folder detail, the queue sheet, EQ, settings, the widget, and process-death restore of the selected tab.
- After every phase, an Opus `code-reviewer` subagent reviews the phase diff. The orchestrator accepts the phase only when there are no CRITICAL or HIGH
  findings and the gates are green.

## 16. Docs to update

- **`.claude/rules/ui-style-guide.md`:** rewrite §2–§8 with the tokens, dimensions, components and screen blueprints from this spec. It
  stays the binding visual contract. Remove the "never 'Tracks'" note and replace it with the UI-label exception.
- **`.claude/rules/model-vocabulary.md`:**
  - Add a "UI label exception" section: user-facing strings say "Tracks" (tab, counts), while code identifiers stay `Song`.
  - Add `Folder`, plus `Artist.artworkUri`.
- **`.claude/rules/navigation-conventions.md`:** document the `Home` start destination, the removal of the bottom nav, and `FolderDetail`.
- **`CLAUDE.md`:**
  - Move the three "Post-1.0 cuts" to shipped.
  - Update the `:feature:library` and `:core:media` blurbs: tabs, folders, queue.
  - DB v4.
  - New screens.
  - Status.
- **Widget agent and skill docs:** only if the visual change touches documented behavior.
- **`docs/design/oneui-measurements.md`:** add the real density and font scale, plus the calibration results.

## 17. Phases

Each phase ends with green gates (§15), an Opus code review, the orchestrator's acceptance, and a "ready to commit" report. The user
triggers commits.

| # | Phase | Owner agents (all `model: "opus"`) | Exit criteria |
|---|---|---|---|
| 1 | Tokens (`Color`, `Type`, `Shape`, `Dimens`), `RollaIcons`, the component kit with previews | m3-design-system-agent, ui-builder | Kit previews render in dark, light and fontScale 1.5. Contrast unit test for every documented pairing. Existing screens still compile on the new tokens. |
| 2 | Home shell: routes, `HomeScreen`, `OneUiTabRow` + pager, `ContentPanel`, mini-player overlay and inset local, bottom nav removed. Tracks and Playlists tabs restyled. `SongSelectionState`. | navigation-agent, ui-builder, viewmodel-architect | App starts on Home > Tracks. Swipe and tap tabs. Selection mode works. Smoke-suite paths for Tracks and Playlists pass. Shared-element transition intact. |
| 3 | Now Playing (background, seekbar, transport, volume, overflow), queue (`:core:media` + `QueueSheet`), mini-player restyle, Equaliser, Settings | audio-engineer, ui-builder, equalizer-agent | Queue mapping tests, Now Playing and EQ ViewModel tests and settings tests pass. No dead controls left in these screens. |
| 4a | Favourites, Albums and Artists tabs (DAO queries, repositories, `Artist.artworkUri`, ViewModels, UI) | data-layer-agent, ui-builder, viewmodel-architect | DAO tests on device. Tabs render real data. Navigation to the detail screens works. |
| 4b | Folders: migration v4, scanner `FolderPaths`, indexer backfill, `FolderRepository`, Folders tab, `FolderDetail` route and screen | data-layer-agent, media-scanning-agent, navigation-agent, ui-builder | Migration test and `FolderPaths` tests pass. An upgraded install backfills folders on the first sync. |
| 5 | `FastScrollRail` on Tracks, Favourites, Playlists, Artists and Folders | ui-builder, compose-animation-agent | Index tests pass. Tap and drag jump correctly. TalkBack actions present. No jank (compose-performance-auditor pass). |
| 6 | Secondary screens (Search, details, tag editors, About/Licenses/Privacy, sheets, dialogs, menus) and the widget | ui-builder, widget-agent | No Material icon or hardcoded value outside the documented exceptions. Widget renders on the device. |
| 7 | Device calibration (§14), docs (§16), baseline profile regeneration, final gate, final review | m3-design-system-agent, build-tooling-agent, code-reviewer, test-writer | §1 criteria met. Calibration evidence saved. CLAUDE.md and rules updated. |

## 18. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Density and font scale differ from the 3.0 assumption | Calibration (§14) recomputes every dimension and type size from the measured px. Tokens are centralised, so it is a one-file change. |
| Pager horizontal swipes fight the A–Z rail drag or the drag-to-reorder | The rail consumes vertical drags only. Reorder lives in PlaylistDetail, not in the pager. Selection mode disables pager scroll. |
| The mini-player overlay hides the last list items | `LocalMiniPlayerInset` is applied as bottom `contentPadding` on every list. The smoke test scrolls to the end of the Tracks list and asserts the last row is visible. |
| The shared-element transition breaks when the mini-player moves out of `bottomBar` | Both endpoints stay inside the same `SharedTransitionLayout`. The phase 2 exit criteria include a manual check. |
| Migration backfill rewrites many rows on the first sync after upgrade | One-time cost, under the indexer's existing mutex. Rows only change when `folder_path IS NULL`. |
| The baseline profile goes stale after the UI rewrite | It is regenerated in phase 7 on the managed device. Startup and scroll benchmarks are compared with v1.0 numbers. |
| Many existing UI tests break | Each phase updates the tests it touches as part of its exit criteria. Tests are never deleted to go green. |
| AA regressions from the new palette | A contrast unit test in `:core:designsystem` checks every documented foreground/background pairing against its threshold (4.5 text, 3.0 non-text). |
