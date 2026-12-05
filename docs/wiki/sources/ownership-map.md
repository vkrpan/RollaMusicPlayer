---
type: source
summary: "CODEOWNERS-style map: one primary owner agent per path, required reviewers for cross-cutting files, and the lifecycle agents' cross-cutting roles."
aliases: ["Ownership map", "docs/03 Modules/Agents/Ownership map.md", "docs/agents/Ownership map.md"]
tags: [source]
sources: []
updated: 2026-12-05
---
# Source: Ownership map (formerly OWNERSHIP.md)

CODEOWNERS-style map: one primary owner agent per path, required reviewers for cross-cutting files, and the lifecycle
agents' cross-cutting roles.

**What it covers:** gives every path exactly one primary owner agent and names required reviewers for the
cross-cutting files (`RollaApp.kt`, `MainActivity.kt`, the manifest, `:core:model`, DI modules, `CLAUDE.md`). Moved
from the repo root `OWNERSHIP.md` into the vault on 2026-11-08; updated 2026-12-05 for the lifecycle agents
([[agent-lifecycle]]), and points to `CLAUDE.md` § Agents: who to dispatch when for the stage-by-stage dispatch.

**Key decisions it records:**
- One primary owner per path; cross-cutting files list required reviewers ([[agent-module-ownership]]).
- `:core:model` is governed, not owned ([[core-model-governance]]).
- Features never reach across ([[multi-module-architecture]]).
- `:app` is not one agent's: navigation → navigation-agent, ViewModels → viewmodel-architect, `RollaApp.kt` →
  build-tooling-agent, `MainActivity.kt` → ui-builder, a file no row names → [[agent-kotlin-developer]]
  ([[module-app]]).
- [[module-core-common]] and [[module-core-sync]] (the only network code) → [[agent-kotlin-developer]], since
  2026-12-05; [[module-core-tagio]] → tag-editor-agent; [[module-core-testing]] → [[agent-test-writer]].
- [[module-feature-equalizer]] is split: equalizer-agent for state and logic (and the effect in `:core:media`),
  ui-builder for layout-only changes.
- `docs/**` except `docs/wiki/` → [[agent-vault-keeper]]; `docs/wiki/` only through the `/wiki-*` commands
  ([[llm-wiki]]).
- Cross-cutting roles: cross-module Kotlin → [[agent-kotlin-developer]]; a failing Gradle task →
  [[agent-gradle-build-fixer]] (intended build changes stay with build-tooling-agent); new tests for test-only tasks
  and untested behaviour → [[agent-test-writer]]; running and triaging tests → [[agent-test-runner]]; every change →
  [[agent-code-reviewer]] (read-only).
- The manifest is edited by section owners only.
- A dedicated app-shell agent only if `:app` grows; the map can generate a real `.github/CODEOWNERS` later.

## Mentions
[[agent-module-ownership]], [[agent-lifecycle]], [[core-model-governance]], [[multi-module-architecture]],
[[song-not-track]], [[llm-wiki]], [[agent-kotlin-developer]], [[agent-gradle-build-fixer]], [[agent-test-writer]],
[[agent-test-runner]], [[agent-code-reviewer]], [[agent-vault-keeper]], [[module-app]], [[module-core-model]],
[[module-core-common]], [[module-core-sync]], [[module-core-tagio]], [[module-core-database]],
[[module-core-datastore]], [[module-core-data]], [[module-core-media]], [[module-core-designsystem]],
[[module-core-ui]], [[module-core-permissions]], [[module-core-testing]], [[module-feature-library]],
[[module-feature-search]], [[module-feature-player]], [[module-feature-equalizer]], [[module-feature-playlists]],
[[module-feature-tageditor]], [[module-feature-settings]], [[module-feature-widget]], [[module-build-logic]],
[[module-baselineprofile]]

## Related
[[agent-module-ownership]], [[agent-lifecycle]], [[core-model-governance]], [[multi-module-architecture]],
[[module-app]], [[module-core-sync]], [[module-core-common]], [[module-feature-equalizer]], [[claude-md]]

## Disagreements & open questions
- The `:app/.../di/**` rows (AppModule, DatabaseModule, MediaModule, ImageModule, PreferencesModule) do not match the
  code: there is no `di/` package in `:app`, `DatabaseModule` is in [[module-core-database]], `PreferencesModule` in
  [[module-core-datastore]], and no `MediaModule` or `ImageModule` exists ([[module-app]]). Still so on 2026-12-05.
- The map's own note says some paths predate the One UI redesign.
- The map's closing note says [[agent-kotlin-developer]] covers "other `:app` Kotlin", while the `CLAUDE.md` quick
  map sends other `:app` files to "their row in the Ownership map". They agree: the `:app/` row itself sends a file
  no row names to kotlin-developer.
