---
type: agent
status: active
date: 2026-12-05
source: ".claude/agents/test-runner.md; spec [[2026-12-05-lifecycle-agents-design]]"
model: opus
tags: [agent, lifecycle, testing]
related: ["[[Agents]]", "[[Lifecycle agents beside module owners]]", "[[Testing]]", "[[test-writer]]", "[[Troubleshooting]]", "[[Device safety]]"]
---

# test-runner

Runs the JVM tests for what changed, triages every failure, and fixes a wrong test or reports the product bug. Writing
new tests for new behaviour belongs to [[test-writer]].

- **Definition (source of truth):** `.claude/agents/test-runner.md`
- **Owns / works in:** no module; the test sources of the modules a change touched (and of their dependants when a
  shared `:core` API changed)
- **Dispatch:** lifecycle step 3 in `CLAUDE.md` § Agents: who to dispatch when, after every code change and whenever a
  test fails; `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator verifies.

**Hard rules from its definition:**
- Reads [[Troubleshooting]] § Tests first ([[Stale test XML fakes a RED]]).
- Runs `./gradlew :<module>:testDebugUnitTest` (`:core:model:test`) per module, 600000 ms timeout; a verdict needs this
  run's result line, and "no results" is an error, never a pass.
- Classifies each failure: a wrong test is fixed with the reason; a product bug is reported with the failing assertion,
  never patched; a flaky test is re-run alone three times and the count reported.
- Never deletes, `@Ignore`s or weakens an assertion without the main session's approval; never commits.
- Device tests only when the main session asks, on the Motorola only (`ANDROID_SERIAL=ZY22MBNVB4`), under
  [[Device safety]].
