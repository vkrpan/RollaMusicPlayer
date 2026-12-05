---
type: source
summary: "The kotlin-developer agent definition: implements Kotlin that spans modules or sits in :core:sync or :core:common."
aliases: [".claude/agents/kotlin-developer.md", "kotlin-developer definition"]
tags: [source, agents]
sources: []
updated: 2026-12-05
---
# Source: .claude/agents/kotlin-developer.md

The kotlin-developer agent definition: implements Kotlin that spans modules or sits in :core:sync or :core:common.

**What it covers:** the Claude Code subagent [[agent-kotlin-developer]] (added 2026-12-05): frontmatter (`model: opus`,
tools Read, Edit, Write, Grep, Glob, Bash), what it reads first, its steps, rules, completion criterion and report.

**Key decisions it records:**
- Scope: cross-module work and the modules no other agent owns, [[module-core-sync]] and [[module-core-common]]. Work
  inside one owned module, or one owned file of [[module-app]], goes to that owner ([[agent-module-ownership]]).
- It reads `.claude/rules/kotlin-style.md` and `model-vocabulary.md` always, the UI, navigation or Media3 rules when they
  apply, and the vault's rules index and area notes.
- Test first when behaviour changes (JUnit 4, MockK, Turbine, Robolectric, fakes from [[module-core-testing]]); keep
  the module graph ([[multi-module-architecture]]); network code only in [[module-core-sync]]
  ([[offline-privacy-architecture]]); tokens and kit only ([[one-ui-design-system]]); `Song` in code
  ([[song-not-track]]).
- Edits with Edit and Write (a hook refuses shell writes to `.md`); Gradle runs get a 600000 ms timeout; never commits;
  touches a phone only as the Device safety rule allows.
- Done when each touched module's `testDebugUnitTest` (`:core:model:test` for the JVM module) passes and
  `spotlessCheck detekt checkNoNetwork` exits 0. Failures it cannot fix go to [[agent-gradle-build-fixer]] or
  [[agent-test-runner]].
- The report lists vault entities for [[agent-vault-keeper]] and ends with `Cross-system impact` (the `ROLLA_TAGS`
  field, the tag list file and the sync API are shared with AFE and YPS; [[custom-tags]]).

## Mentions
[[agent-kotlin-developer]], [[agent-lifecycle]], [[agent-module-ownership]], [[module-core-sync]],
[[module-core-common]], [[module-app]], [[module-core-testing]], [[multi-module-architecture]],
[[offline-privacy-architecture]], [[one-ui-design-system]], [[song-not-track]], [[custom-tags]],
[[agent-gradle-build-fixer]], [[agent-test-runner]], [[agent-vault-keeper]]

## Related
[[agent-kotlin-developer]], [[agent-lifecycle]], [[claude-md]]
