---
type: agent
status: active
date: 2026-12-05
source: ".claude/agents/gradle-build-fixer.md; spec [[2026-12-05-lifecycle-agents-design]]"
model: opus
tags: [agent, lifecycle, build]
related: ["[[Agents]]", "[[Lifecycle agents beside module owners]]", "[[Troubleshooting]]", "[[build-tooling-agent]]", "[[build-logic]]"]
---

# gradle-build-fixer

Fixes a failing Gradle build: Kotlin or KSP compile errors, Room schema errors, Spotless, detekt, `checkNoNetwork` and
the release checks (`checkReleaseManifestPermissions`, `checkReleaseNetworkLibraries`). Intended build changes (a new
dependency, a convention plugin, R8 rules) stay with [[build-tooling-agent]].

- **Definition (source of truth):** `.claude/agents/gradle-build-fixer.md`
- **Owns / works in:** no module; the failing task's files, build files only to repair them
- **Dispatch:** lifecycle step 2 in `CLAUDE.md` § Agents: who to dispatch when, the moment a Gradle task fails and
  before other work continues; `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator
  verifies.

**Hard rules from its definition:**
- Reads [[Troubleshooting]] first and matches the symptom before guessing (for example [[Spotless and line endings]],
  [[Detekt thresholds and BOMs]], [[Windows Gradle daemon locks]]).
- A privacy gate that fires is reported, never dodged: no widened allowlist, no code moved out of reach of the check
  ([[Privacy first, LAN sync only]]).
- Fixes the cause. `@Suppress`, a detekt baseline entry, a deleted block or a skipped test needs the main session's
  approval and its reason in the report. A fix that changes behaviour is listed as one.
- A dependency version change needs the main session's approval.
- Edits with Edit and Write, never `sed -i`; never commits.
- Done when the failing task and `spotlessCheck detekt checkNoNetwork` exit 0, both result lines quoted. A test failure
  it did not cause goes to [[test-runner]].
