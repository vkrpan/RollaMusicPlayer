---
type: entity
summary: "Convention plugins (an included build) plus the version catalog and root Gradle files."
aliases: ["build-logic"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]"]
updated: 2026-12-05
---
# build-logic

Convention plugins (an included build) plus the version catalog and root Gradle files.

Convention plugins (`RollaAndroidApplicationPlugin`, `RollaAndroidLibraryPlugin`, …) in an included build, with
`gradle/libs.versions.toml`, the root build files, ProGuard rules and detekt config. Sets `compileSdk 36`,
`minSdk 24` and `targetSdk 34` ([[tech-stack]]).

- **Owner:** build-tooling-agent ([[agent-module-ownership]]).
- Enforces "LAN sync only" at build level ([[offline-privacy-architecture]]): the root `checkNoNetwork` allows
  `java.net` / `javax.net` imports only under `core/sync/src/` ([[module-core-sync]]); `app/build.gradle.kts` adds
  `checkReleaseManifestPermissions` (exact allowlist, `INTERNET` on it) and `checkReleaseNetworkLibraries` (no
  network-library module in the release runtime classpath except Coil's OkHttp), both wired into `check`.

## Related
[[claude-md]], [[ownership-map]], [[tech-stack]], [[agent-module-ownership]], [[offline-privacy-architecture]], [[module-core-sync]]
Vault: [[build-logic]], [[Multi-module architecture]], [[Detekt thresholds and BOMs]], [[Compose stability config location]], [[AGP 8.13 lint gotchas]], [[Spotless and line endings]]
