---
type: source
summary: "The test-runner agent definition: runs the touched modules' JVM tests and classifies every failure with evidence."
aliases: [".claude/agents/test-runner.md", "test-runner definition"]
tags: [source, agents, testing]
sources: []
updated: 2026-12-05
---
# Source: .claude/agents/test-runner.md

The test-runner agent definition: runs the touched modules' JVM tests and classifies every failure with evidence.

**What it covers:** the subagent [[agent-test-runner]] (added 2026-12-05): frontmatter (`model: opus`, tools Read,
Edit, Write, Grep, Glob, Bash), its steps, device-test policy, rules, completion criterion and report.

**Key decisions it records:**
- Maps the changed files to Gradle modules, adding dependants of a changed `:core` API ([[multi-module-architecture]]),
  and runs `./gradlew :<module>:testDebugUnitTest` (`:core:model:test` for the JVM module) with output to a log.
- Evidence rules: a verdict needs this run's result line; "no results" is an error. A task that ends `UP-TO-DATE` or
  `FROM-CACHE` ran no tests, so a verdict that must come from this run uses `--rerun`; the counts come from this run's
  `build/test-results/testDebugUnitTest/*.xml`, because Gradle prints none on success.
- Each failure is classified: the test is wrong (fix it, say why), the product is wrong (report it, never patch product
  code), or flaky (re-run alone three times, report the count).
- Device tests only when asked, on the Motorola `ZY22MBNVB4`, under the Device safety rule.
- Never deletes, `@Ignore`s or weakens an assertion without approval; never commits; 600000 ms timeout on every Gradle
  run.
- Writing new tests belongs to [[agent-test-writer]].

## Mentions
[[agent-test-runner]], [[agent-lifecycle]], [[agent-test-writer]], [[multi-module-architecture]], [[module-core-model]]

## Related
[[agent-test-runner]], [[agent-lifecycle]], [[claude-md]]
