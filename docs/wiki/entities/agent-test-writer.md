---
type: entity
summary: "Subagent that writes new unit, Room and Compose UI tests for test-only tasks and behaviour that landed without a test."
aliases: ["test-writer"]
tags: [agent, testing]
sources: ["[[sources/test-writer-definition]]", "[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# test-writer (agent)

Subagent that writes new unit, Room and Compose UI tests for test-only tasks and behaviour that landed without a test.

Defined in `.claude/agents/test-writer.md` ([[test-writer-definition]]); narrowed 2026-12-05 to the writing half of
stage 3 of the [[agent-lifecycle]]. It owns [[module-core-testing]] ([[agent-module-ownership]]).

**When it runs:** a test-only task, or behaviour that landed untested (for example the main session's own one-file
edit). The implementing agents write their own tests first, so it is not dispatched after every change; running and
triaging tests is [[agent-test-runner]]'s. The spec had "new behaviour needs tests → test-writer"; the final review
moved that to the implementers' test-first step to end the overlap ([[lifecycle-agents-spec]]).

**What it does:** writes focused, deterministic tests (Given-When-Then, factory data, fakes for behaviour, mocks for
interactions), each seen to fail first; [[module-core-sync]] is tested through fakes, never a real network
([[offline-privacy-architecture]]). The project measures no coverage percentage and has no CI.

**Done when:** each new test failed first and `testDebugUnitTest` passes for every touched module.

## Related
[[test-writer-definition]], [[agent-lifecycle]], [[agent-test-runner]], [[module-core-testing]], [[claude-md]]
Vault: [[test-writer]], [[Agents]], [[Lifecycle agents beside module owners]], [[Testing]], [[Compose test geometry traps]], [[Robolectric screens and pixel tests]], [[Compose text overflow and Robolectric SDK in tests]], [[Seed Media3 shuffle in tests]]

## Disagreements & open questions
- Its body names JUnit 5, Truth and Faker; the version catalog has JUnit 4.13.2 and neither of the others. Code wins
  ([[test-writer-definition]], [[tech-stack]]). The plan's Task 2 fixed only lines contradicting the LAN sync rule, so
  these stayed ([[lifecycle-agents-plan]]).
