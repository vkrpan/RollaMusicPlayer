---
type: entity
summary: "Subagent that runs the touched modules' JVM tests after every change and classifies each failure with evidence."
aliases: ["test-runner"]
tags: [agent, testing]
sources: ["[[sources/test-runner-definition]]", "[[sources/claude-md]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# test-runner (agent)

Subagent that runs the touched modules' JVM tests after every change and classifies each failure with evidence.

Defined in `.claude/agents/test-runner.md` ([[test-runner-definition]]); added 2026-12-05 as the running half of stage
3 of the [[agent-lifecycle]]. Writing new tests is [[agent-test-writer]]'s half ([[lifecycle-agents-spec]], [[lifecycle-agents-plan]] Tasks 1 and 6).

**When it runs:** after every code change, and whenever a test fails.

**What it does:** maps the changed files to modules (plus dependants of a changed `:core` API;
[[multi-module-architecture]]), runs each module's `testDebugUnitTest` (`:core:model:test` for [[module-core-model]]),
and sorts each failure into wrong test (fixed, with the reason), product bug (reported, never patched) or flaky
(re-run alone three times).

**Evidence:** a verdict needs this run's result line. A task that ends `UP-TO-DATE` or `FROM-CACHE` ran no tests, so it
re-runs with `--rerun`; counts come from this run's result XML, since Gradle prints none on success. Its first smoke run
(2026-12-05, `:core:sync`) found that gap: 295 tests, all green.

**Limits:** device tests only on request, on the Motorola, under the Device safety rule; never weakens or `@Ignore`s an
assertion without approval; never commits.

## Related
[[test-runner-definition]], [[agent-lifecycle]], [[agent-test-writer]], [[module-core-sync]], [[claude-md]], [[lifecycle-agents-spec]]
Vault: [[test-runner]], [[Agents]], [[Lifecycle agents beside module owners]], [[Testing]], [[Stale test XML fakes a RED]], [[Robolectric looper, dialogs and debounce]], [[Compose test geometry traps]], [[adb on the Motorola]], [[Windows Gradle daemon locks]]
