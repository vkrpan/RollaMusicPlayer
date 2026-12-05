---
type: entity
summary: "App shell: Application, MainActivity, the NavHost, the DI root and the Home screen."
aliases: [":app"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase3-plan]]", "[[sources/custom-tags-phase4-plan]]", "[[sources/module-agent-definitions]]", "[[sources/tag-sync-phase-a-plan]]", "[[sources/tag-sync-phase-b-plan]]", "[[sources/tag-sync-phase-d-plan]]"]
updated: 2026-12-05
---
# :app

App shell: Application, MainActivity, the NavHost, the DI root and the Home screen.

The shell that wires everything: `RollaApp` (Hilt root, Coil `ImageLoader` with the [[per-track-artwork]]
interceptor), `MainActivity` (edge-to-edge, theme entry), the navigation graph and the Home screen with its six tabs.

- **Depends on:** every `:core:*` and `:feature:*` module; nothing depends on it ([[multi-module-architecture]]).
- **Owners:** split. [[agent-module-ownership]] gives `RollaApp.kt` to build-tooling-agent, `MainActivity.kt` to
  ui-builder, `navigation/**` to navigation-agent and the ViewModels (`HomeViewModel`, `MainViewModel`,
  `SongCustomTagsViewModel`) to viewmodel-architect; a file no row names falls to [[agent-kotlin-developer]]
  (2026-12-05). The manifest is split by section.
- **Routes:** type-safe `@Serializable` routes in `navigation/Routes.kt`; `Home` is the start destination.
- **Custom tags phase 3:** route `ManageCustomTags` (no mini-player) and the Home ⋮ "Manage tags" item
  ([[custom-tags-phase3-plan]]).
- **Custom tags phase 4:** provides `LocalSongCustomTags`; route `FindTracks` ([[custom-tags-phase4-plan]]).
- **Tag sync** ([[tag-sync]]): route `PairWithPc` (mini-player hidden) ([[tag-sync-phase-b-plan]]); `MainActivity`'s
  Manage tags destination asks for `POST_NOTIFICATIONS` (API 33+) once after a pairing, for the file-update
  notification, and a denial needs no handling ([[module-core-sync]], [[offline-privacy-architecture]]); `RollaApp`
  starts `TagSyncTriggers` in `onCreate` and calls `onAppStarted()` on every foreground ([[tag-sync-phase-d-plan]]).
  The release checks in `app/build.gradle.kts` (`checkReleaseManifestPermissions`, `checkReleaseNetworkLibraries`)
  were added for it ([[tag-sync-phase-a-plan]]).

## Related
[[claude-md]], [[ownership-map]], [[per-track-artwork]], [[multi-module-architecture]], [[agent-module-ownership]], [[module-core-database]], [[module-core-datastore]], [[module-core-sync]]

## Disagreements & open questions
- [[ownership-map]] lists `:app/.../di/AppModule.kt` and `:app/.../di/**` (DatabaseModule, MediaModule,
  ImageModule, PreferencesModule). The code has no `di/` package in `:app`: `DatabaseModule` lives in
  [[module-core-database]], `PreferencesModule` in [[module-core-datastore]], there is no `MediaModule` or `ImageModule`, and Coil
  is configured in `RollaApp`. Code wins; the map's DI rows are stale.
