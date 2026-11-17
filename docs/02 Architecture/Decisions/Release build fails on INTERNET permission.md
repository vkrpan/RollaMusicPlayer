---
type: decision
adr: "ADR-009"
status: superseded
date: 2026-07-23
source: "v1 Phase 8 release build (`1f86d53`, `074e994`); CLAUDE.md shipped table"
tags: [release, build, privacy]
related: ["[[Decisions]]", "[[Offline and privacy first]]", "[[Release ships unsigned without a signing config]]", "[[build-tooling-agent]]"]
---

# Release build fails on INTERNET permission

**Decision:** the Gradle task `checkReleaseManifestNoInternet` reads the real **merged** release manifest and fails
`./gradlew check` if `INTERNET` (or a similar network permission) appears, including one pulled in by a dependency.

**Why:** [[Offline and privacy first]] (superseded) must not depend on reviewers noticing a transitive permission.

**How it is used:** part of every release gate (`assembleRelease checkReleaseManifestNoInternet`).

> [!warning] Superseded (2026-11-17)
> Tag sync phase A replaced the task with `checkReleaseManifestPermissions`: an exact allowlist of the release
> manifest's permissions in `app/build.gradle.kts` (the 8 the app had plus `INTERNET`); any other permission fails
> `check`. See [[Privacy first, LAN sync only]] § How to apply and [[core-sync]].

> [!note] To be replaced (2026-11-15)
> The offline rule was replaced by [[Privacy first, LAN sync only]] ([[Network is allowed for LAN tag sync only]]). The check stays in the code until the LAN sync phase. That phase replaces it with a check that allows `INTERNET` and still fails on network SDKs or other network permissions, and marks this decision superseded.
