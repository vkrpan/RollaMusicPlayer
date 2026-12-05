---
type: knowledge
status: active
date: 2026-10-21
source: "Phase 6b Task 3, 2026-10-21"
tags: [testing, gradle, mutation]
related: ["[[Knowledge]]", "[[Windows Gradle daemon locks]]"]
---

# Stale test XML fakes a RED

**Symptom:** a mutation run "fails" as expected, but the failure is from the previous run.

**Cause:** when Gradle fails before the test task runs (e.g. a locked `classes.jar`), `build/test-results/<task>/*.xml`
still holds the old failure.

**Fix:** clear those XMLs before each mutation run, and quote a RED only when the log shows
`> Task …testDebugUnitTest FAILED` plus the failing assertion line.

**The GREEN twin (2026-12-05):** a test task that ends `UP-TO-DATE` or `FROM-CACHE` ran no tests, yet the build says
`BUILD SUCCESSFUL`. Gradle prints no counts on success (no `testLogging` is configured). When a verdict must come
from this run, add `--rerun` and count the tests in this run's `build/test-results/testDebugUnitTest/*.xml` (found by
the first [[test-runner]] smoke run; its body carries the rule).
