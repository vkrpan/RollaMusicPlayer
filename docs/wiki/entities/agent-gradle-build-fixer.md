---
type: entity
summary: "Subagent that turns a failing Gradle build green at the root cause, before other work continues."
aliases: ["gradle-build-fixer"]
tags: [agent, build]
sources: ["[[sources/gradle-build-fixer-definition]]", "[[sources/claude-md]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# gradle-build-fixer (agent)

Subagent that turns a failing Gradle build green at the root cause, before other work continues.

Defined in `.claude/agents/gradle-build-fixer.md` ([[gradle-build-fixer-definition]]); added 2026-12-05 as stage 2 of
the [[agent-lifecycle]] ([[lifecycle-agents-spec]], [[lifecycle-agents-plan]] Task 1); before it, no agent fixed a
failing build.

**When it runs:** the moment a Gradle task fails: Kotlin or KSP compile, Room schema, Spotless, detekt, `checkNoNetwork`
or the release checks `checkReleaseManifestPermissions` and `checkReleaseNetworkLibraries` ([[module-build-logic]]).

**What it does:** matches the symptom in the vault's Troubleshooting page, reproduces the exact failing task, classifies
each failure and fixes the cause. A privacy gate that fires is reported as a breach; it never widens an allowlist or
moves code to dodge the check ([[offline-privacy-architecture]]). Intended build changes are build-tooling-agent's
([[module-agent-definitions]]).

**Limits:** `@Suppress`, a detekt baseline entry or a skipped test needs the main session's approval; behaviour changes
are listed; never commits.

**Done when:** the failing task and `spotlessCheck detekt checkNoNetwork` exit 0. Test failures it did not cause go to
[[agent-test-runner]].

## Related
[[gradle-build-fixer-definition]], [[agent-lifecycle]], [[module-build-logic]], [[offline-privacy-architecture]],
[[claude-md]], [[lifecycle-agents-spec]]
Vault: [[gradle-build-fixer]], [[Agents]], [[Lifecycle agents beside module owners]], [[AGP 8.13 lint gotchas]], [[Spotless and line endings]], [[Windows Gradle daemon locks]], [[git commit hook needs a long timeout]]
