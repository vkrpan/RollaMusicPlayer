---
type: concept
summary: "Every path has one primary owner agent; cross-cutting files name required reviewers."
aliases: ["CODEOWNERS"]
tags: [agents, ownership]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/vault-keeper-definition]]", "[[sources/module-agent-definitions]]", "[[sources/kotlin-developer-definition]]", "[[sources/test-writer-definition]]"]
updated: 2026-12-05
---
# Agent ↔ module ownership

Every path has one primary owner agent; cross-cutting files name required reviewers.

From [[ownership-map]] and the quick map in [[claude-md]]. Principles: one primary owner per path;
cross-cutting files list required reviewers; shared contracts are governed, not owned ([[core-model-governance]]);
features never reach across ([[multi-module-architecture]]). Since 2026-12-05 the owners are stage 1 of the
[[agent-lifecycle]]: Kotlin inside one owned module goes to its owner, anything else to [[agent-kotlin-developer]].
Each module agent's trigger is in [[module-agent-definitions]].

| Module / path | Primary owner |
|---|---|
| [[module-app]] `navigation/**` | navigation-agent |
| [[module-app]] `RollaApp.kt` | build-tooling-agent (reviewers: audio-engineer, permissions-agent, ui-builder) |
| [[module-app]] `MainActivity.kt` | ui-builder (reviewers: navigation-agent, m3-design-system-agent) |
| [[module-app]] ViewModels (`HomeViewModel`, `MainViewModel`, …) | viewmodel-architect |
| [[module-app]] a file no row names | [[agent-kotlin-developer]] |
| [[module-core-model]] | none (shared contract) |
| [[module-core-common]] | [[agent-kotlin-developer]] (code-reviewer before 2026-12-05) |
| [[module-core-sync]] | [[agent-kotlin-developer]] (no owner before 2026-12-05) |
| [[module-core-database]], [[module-core-datastore]], [[module-core-data]] repositories | data-layer-agent |
| [[module-core-data]] `scanner/**` | media-scanning-agent |
| [[module-core-media]] playback / `equalizer/**` | audio-engineer / equalizer-agent |
| [[module-core-designsystem]] | m3-design-system-agent |
| [[module-core-ui]] | ui-builder |
| [[module-core-permissions]] | permissions-agent |
| [[module-core-tagio]] | tag-editor-agent |
| [[module-core-testing]] | [[agent-test-writer]] |
| [[module-feature-library]], [[module-feature-search]], [[module-feature-player]], [[module-feature-playlists]], [[module-feature-settings]] | ui-builder + viewmodel-architect |
| [[module-feature-equalizer]] | equalizer-agent (state and logic) + ui-builder (layout-only changes) |
| [[module-feature-tageditor]] | tag-editor-agent (IO), ui-builder (screens) |
| [[module-feature-widget]] | widget-agent |
| [[module-build-logic]], [[module-baselineprofile]], version catalog, CI | build-tooling-agent |
| `docs/` vault, not `docs/wiki/` ([[knowledge-vault]]) | [[agent-vault-keeper]], dispatched by the controller before a task that changed code or docs is reported done |

Roles without a module: compose-animation-agent (motion on any screen), compose-performance-auditor (read-only
recomposition audits), [[agent-code-reviewer]] (read-only reviewer of every change), [[agent-gradle-build-fixer]] (a
failing Gradle task; intended build changes stay with build-tooling-agent) and [[agent-test-runner]] (running and
triaging tests). The manifest is split by section: permissions → permissions-agent, the playback `<service>` →
audio-engineer, the widget `<receiver>` → widget-agent.

## Related
[[claude-md]], [[ownership-map]], [[agent-lifecycle]], [[module-agent-definitions]], [[agent-kotlin-developer]], [[agent-code-reviewer]], [[agent-test-writer]], [[agent-test-runner]], [[agent-gradle-build-fixer]], [[agent-vault-keeper]], [[module-core-sync]], [[module-core-tagio]], [[core-model-governance]], [[multi-module-architecture]], [[module-app]], [[module-core-model]], [[module-core-common]], [[module-core-database]], [[module-core-datastore]], [[module-core-data]], [[module-core-media]], [[module-core-designsystem]], [[module-core-ui]], [[module-core-permissions]], [[module-core-testing]], [[module-feature-library]], [[module-feature-search]], [[module-feature-player]], [[module-feature-playlists]], [[module-feature-settings]], [[module-feature-equalizer]], [[module-feature-tageditor]], [[module-feature-widget]], [[module-build-logic]], [[module-baselineprofile]]
Vault: [[Ownership map]], [[Agents]]

## Disagreements & open questions
- Resolved 2026-12-05: the [[ownership-map]] now has the `docs/` → vault-keeper row the [[claude-md]] quick map had.
- Resolved 2026-12-05: `:app` ViewModels were claimed by both viewmodel-architect and kotlin-developer, and
  `:feature:equalizer` by both equalizer-agent and ui-builder; the final review of the lifecycle change gave each one
  owner (table above).
- The map's `:app/.../di/**` rows name DI modules in `:app` that do not exist there (see [[module-app]]). Code wins.
- The map suggests a dedicated app-shell agent if `:app` grows; none has been created.
