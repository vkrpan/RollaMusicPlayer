---
type: agent
status: active
date: 2026-12-05
source: ".claude/agents/test-writer.md (scope narrowed 2026-12-05, spec [[2026-12-05-lifecycle-agents-design]])"
model: opus
tags: [agent, lifecycle, testing]
related: ["[[Agents]]", "[[Lifecycle agents beside module owners]]", "[[core-testing]]", "[[test-runner]]", "[[Testing]]"]
---

# test-writer

Writes new unit, Room and Compose UI tests for test-only tasks and for behaviour that landed without a test; the
implementing agents write their own tests first. Running the suite and triaging failures belongs to [[test-runner]]
(since 2026-12-05).

- **Definition (source of truth):** `.claude/agents/test-writer.md`
- **Owns / works in:** [[core-testing]], and the test sources of the modules whose behaviour changed
- **Dispatch:** lifecycle step 3 in `CLAUDE.md` § Agents: who to dispatch when, when new behaviour needs tests;
  `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator verifies.

**Hard rules from its definition:**
- Watch each test fail before trusting it: the report carries the RED then GREEN result lines for each new test (or,
  for existing code, names the change that would make it fail).
- `./gradlew :<module>:testDebugUnitTest` (`:core:model:test`) passes for every module it touched, 600000 ms timeout,
  result line quoted.
- Tests never reach a real network: network code exists only in [[core-sync]], tested through fakes
  (`TagSyncEngineFakes.kt`); every other feature works with no connection ([[Privacy first, LAN sync only]]).
- The old coverage percentage targets and the CI line were removed: the project has neither a coverage gate nor CI.
- Ends its report with `Cross-system impact: none` or the list.
