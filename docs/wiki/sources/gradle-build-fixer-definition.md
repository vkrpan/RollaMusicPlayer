---
type: source
summary: "The gradle-build-fixer agent definition: repairs a failing Gradle build at its root cause, never by widening a gate."
aliases: [".claude/agents/gradle-build-fixer.md", "gradle-build-fixer definition"]
tags: [source, agents, build]
sources: []
updated: 2026-12-05
---
# Source: .claude/agents/gradle-build-fixer.md

The gradle-build-fixer agent definition: repairs a failing Gradle build at its root cause, never by widening a gate.

**What it covers:** the subagent [[agent-gradle-build-fixer]] (added 2026-12-05): frontmatter (`model: opus`, tools
Read, Edit, Write, Grep, Glob, Bash), its failure classes, rules, completion criterion and report.

**Key decisions it records:**
- It repairs build files only; intended build changes (a dependency, a convention plugin, R8 rules) stay with
  build-tooling-agent ([[module-build-logic]]).
- It reads the vault's Troubleshooting page first and reproduces with the exact failing task, starting from the first
  error.
- Failure classes and fixes: Spotless line-ending walls (`spotlessApply`); detekt (fix the code); the privacy gates
  `checkNoNetwork`, `checkReleaseManifestPermissions`, `checkReleaseNetworkLibraries` (report the breach, never widen
  an allowlist; [[offline-privacy-architecture]]); a locked `classes.jar` (`./gradlew --stop`); KSP/Room schema errors
  (migration plus exported schema; [[module-core-database]]); dependency resolution (report; versions need approval);
  Kotlin compile errors.
- `@Suppress`, a detekt baseline entry or a skipped test needs the main session's approval; a fix that changes
  behaviour is listed as one. Every Gradle run gets a 600000 ms timeout. Never commits.
- Done when the failing task and `spotlessCheck detekt checkNoNetwork` exit 0; test failures it did not cause go to
  [[agent-test-runner]].

## Mentions
[[agent-gradle-build-fixer]], [[agent-lifecycle]], [[module-build-logic]], [[offline-privacy-architecture]],
[[module-core-database]], [[agent-test-runner]]

## Related
[[agent-gradle-build-fixer]], [[agent-lifecycle]], [[claude-md]]
