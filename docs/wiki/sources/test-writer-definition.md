---
type: source
summary: "The test-writer agent definition: writes new unit, Room and Compose UI tests for test-only tasks and untested behaviour."
aliases: [".claude/agents/test-writer.md", "test-writer definition"]
tags: [source, agents, testing]
sources: []
updated: 2026-12-05
---
# Source: .claude/agents/test-writer.md

The test-writer agent definition: writes new unit, Room and Compose UI tests for test-only tasks and untested behaviour.

**What it covers:** the subagent [[agent-test-writer]], narrowed on 2026-12-05: frontmatter (`model: opus`, tools
Read, Edit, Write, Grep, Glob, Bash), a scope and conventions header, then a long older body of patterns, templates
and checklists.

**Key decisions it records:**
- Trigger: test-only tasks and behaviour that landed without a test; the implementing agents write their own tests
  first. Running the suite and triaging failures belong to [[agent-test-runner]].
- Out of scope: production code, product bug fixes (report them), design and architecture decisions.
- Conventions: `methodName_givenCondition_expectedResult` or backtick names, Given-When-Then, one logical assertion,
  factory test data, fakes for behaviour and mocks for interactions, fast and deterministic tests.
- Local-first: every feature except LAN tag sync works with no network; [[module-core-sync]] is tested through fakes
  (`TagSyncEngineFakes.kt`), never a real network ([[offline-privacy-architecture]]).
- Done when each new test was seen to fail first and `testDebugUnitTest` passes for every touched module.
- No coverage percentage and no CI: the pre-commit hook runs `spotlessCheck detekt checkNoNetwork` only.
- It owns [[module-core-testing]] ([[agent-module-ownership]]).

## Mentions
[[agent-test-writer]], [[agent-lifecycle]], [[agent-test-runner]], [[module-core-sync]], [[module-core-testing]],
[[offline-privacy-architecture]], [[agent-module-ownership]], [[tech-stack]]

## Related
[[agent-test-writer]], [[agent-lifecycle]], [[claude-md]]

## Disagreements & open questions
- The body's "Testing Frameworks" and "Testing Tools" lists name JUnit 5, Truth and Faker. The code settles it:
  `gradle/libs.versions.toml` pins JUnit 4.13.2 and has no Truth or Faker; MockK 1.13.10, Turbine 1.2.0,
  Robolectric 4.13 and Espresso 3.6.1 are there. The body is stale ([[tech-stack]]).
