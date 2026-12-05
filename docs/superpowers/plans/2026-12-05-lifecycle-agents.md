# Lifecycle agents Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `kotlin-developer`, `gradle-build-fixer` and `test-runner`, fix `code-reviewer`, give every agent a
"when to use" description, and record the dispatch points in `CLAUDE.md` and the vault.

**Architecture:** Agent definitions in `.claude/agents/*.md` (YAML frontmatter plus a body that loads only on
dispatch). `CLAUDE.md` gains an "Agents" section naming the agent for each lifecycle step. The vault records it
through `vault-keeper`, which is its first real run.

**Tech Stack:** Claude Code subagent files; Gradle 8.13 / AGP 8.13.2 commands; Obsidian vault notes.

**Spec:** `docs/superpowers/specs/2026-12-05-lifecycle-agents-design.md`

## Global Constraints

- Every agent: `model: opus` ([[Subagents run on Opus]]).
- Description: one or two sentences, leading with the work, containing "Use proactively" and the trigger.
- Body: Read first → Steps → Rules → Done when → Report. The report ends `Cross-system impact: none` or the list.
- Agents report and never commit or push ([[Commits are user-triggered]]).
- Any `adb` use follows [[Device safety]] and [[Device tests run on the Motorola]] (`-s ZY22MBNVB4`).
- `.md` files are written with the Write and Edit tools only (the hook refuses shell writes).
- Network code is allowed only in `:core:sync` ([[Privacy first, LAN sync only]]); no agent text may call `INTERNET`
  or `HttpsURLConnection` a violation by itself.
- Nothing is committed until the user asks.

## Review Focus

1. Two descriptions that both match one request (e.g. "write tests" matching `test-writer` and `test-runner`): each
   new description names what the neighbour does not. Checked in Task 6, step 2.
2. A new agent file not dispatchable until a session restart: Task 6, step 1 tries a dispatch and reports the result.
3. A Gradle run outliving the Bash 120 s default: every command in the build and test bodies carries the 600 s timeout
   note ([[git commit hook needs a long timeout]]).
4. A module agent body still banning `INTERNET` or OkHttp outright after Task 3: Task 3, step 3 greps for it.
5. `CLAUDE.md`'s old quick map and the new section disagreeing about the owner of a module: Task 4, step 2.

---

### Task 1: The three new agents

**Files:**
- Create: `.claude/agents/kotlin-developer.md`, `.claude/agents/gradle-build-fixer.md`, `.claude/agents/test-runner.md`

**Interfaces:**
- Produces: agent names `kotlin-developer`, `gradle-build-fixer`, `test-runner`, used by Tasks 4–6.

- [ ] **Step 1: Write `kotlin-developer.md`.** Tools `Read, Edit, Write, Grep, Glob, Bash`. Description: implement or
  change Kotlin that spans modules or sits in a module with no owner agent (`:core:sync`, `:core:common`, `:app`
  outside navigation); use proactively for such implementation tasks, plan tasks included. Body:
  - Read first: the `.claude/rules/*.md` that cover the change (kotlin-style always; compose-conventions,
    ui-style-guide for UI; model-vocabulary; navigation-conventions; media3-playback), `docs/07 Development/Rules/Rules.md`,
    the feature and module notes for the area, and the spec or plan task given.
  - Steps: test first when behaviour changes (the project's JUnit/MockK/Turbine/Robolectric stack); smallest change;
    respect [[Module dependency direction]].
  - Done when: `./gradlew :<module>:testDebugUnitTest` (or `:core:model:test`) for each touched module and
    `./gradlew spotlessCheck detekt checkNoNetwork` exit 0, quoted; a failure it cannot fix goes in the report for
    `gradle-build-fixer` or `test-runner`.
  - Report: files changed, test and build result lines, vault entities touched, cross-system impact.
- [ ] **Step 2: Write `gradle-build-fixer.md`.** Description: fix a failing Gradle build, KSP or Room schema error,
  Spotless, detekt, `checkNoNetwork`, `checkReleaseManifestPermissions` or `checkReleaseNetworkLibraries`; use
  proactively the moment one fails, before other work continues. Body:
  - Read first: `docs/06 Operations/Troubleshooting.md` (match the symptom before guessing).
  - Classify: Spotless (CRLF; `./gradlew spotlessApply`, [[Spotless and line endings]]); detekt (fix the code;
    [[Detekt thresholds and BOMs]]); `checkNoNetwork` / release checks (a real privacy breach: report it, never
    widen the allowlist); locked `classes.jar` (`./gradlew --stop`, [[Windows Gradle daemon locks]]); KSP/Room;
    dependency resolution (report; a version change needs the main session's approval).
  - Rules: fix the cause; `@Suppress`, a detekt baseline entry, a deleted block or a skipped test needs the main
    session's approval; keep behaviour.
  - Done when: the failing task and `./gradlew spotlessCheck detekt checkNoNetwork` exit 0 (600 s timeout).
- [ ] **Step 3: Write `test-runner.md`.** Description: run the JVM tests for what changed, triage each failure, fix a
  wrong test or report the product bug; use proactively after every code change and whenever a test fails. New tests
  for new behaviour belong to `test-writer`. Body:
  - Read first: Troubleshooting § Tests ([[Stale test XML fakes a RED]], Robolectric traps).
  - Steps: map changed files to modules; run `./gradlew :<module>:testDebugUnitTest` per module (600 s timeout; run in
    the background if longer); quote the FAILED lines; classify each failure (test wrong vs product bug vs flaky);
    fix a wrong test only with the reason; a product bug is reported, not patched.
  - Device tests (`connectedDebugAndroidTest`) only when the main session asks, with `ANDROID_SERIAL=ZY22MBNVB4` and
    [[Device safety]].
  - Done when: every touched module's tests pass, or each remaining failure is classified with evidence.
- [ ] **Step 4: Verify the frontmatter parses.** Run: a Python one-off that loads each new file's frontmatter with
  `yaml.safe_load` and prints `name`, `tools`, `model` and the description's length. Expected: three names, `opus`,
  descriptions under 400 characters.

### Task 2: `code-reviewer` rewrite, `test-writer` trim

**Files:**
- Modify: `.claude/agents/code-reviewer.md` (whole file), `.claude/agents/test-writer.md` (frontmatter and stale lines)

- [ ] **Step 1: Rewrite `code-reviewer.md`.** Tools `Read, Grep, Glob, Bash` (deviation from the spec's "read-only":
  Bash is for `git diff`/`git log` only, and the body says it never edits). Description:
  review a completed change against the project's rules and its spec; use proactively before every commit or merge
  and at the end of each plan task. Body:
  - Input: a git range or file list, plus the spec or plan task.
  - Checks: the `.claude/rules` and vault Rules that cover the files; spec conformance; [[Module dependency direction]];
    [[Privacy first, LAN sync only]] (network code outside `:core:sync`, a release permission or network library
    outside the allowlist); tokens and kit ([[Build UI from tokens and the kit]]); `Song` in code;
    tests that can fail; [[Device safety]] for scripts.
  - Severity: Critical / Important / Minor; a breach of a binding rule is at least Important.
  - Report: findings with `path:line`, the rule each breaks, a suggested fix; "no findings" lists what was checked.
- [ ] **Step 2: `test-writer.md`.** Description: write new unit, Room or Compose UI tests for new or changed
  behaviour; use proactively when a change adds behaviour; running and triaging belong to `test-runner`. Tools gain
  `Write`. Remove or correct lines claiming "offline-only" behaviour that contradict the LAN sync rule.
- [ ] **Step 3: Verify.** Run: `grep -n -i -E "internet|okhttp|retrofit" .claude/agents/code-reviewer.md
  .claude/agents/test-writer.md`. Expected: every hit is framed by the LAN sync rule, none bans `INTERNET` outright.

### Task 3: The 15 module agents

**Files:**
- Modify: frontmatter of `audio-engineer`, `build-tooling-agent`, `compose-animation-agent`,
  `compose-performance-auditor`, `data-layer-agent`, `equalizer-agent`, `m3-design-system-agent`,
  `media-scanning-agent`, `navigation-agent`, `permissions-agent`, `tag-editor-agent`, `ui-builder`,
  `viewmodel-architect`, `widget-agent` (14 editing agents) and `vault-keeper` (unchanged; listed for the count).

- [ ] **Step 1: Rewrite each description** to "Use for <work> in <module/path>. Use proactively when <trigger>." The
  module comes from [[Ownership map]] and `CLAUDE.md`'s quick map. `build-tooling-agent` is for intended build changes
  (dependencies, convention plugins, R8); a failing build goes to `gradle-build-fixer`, and its description says so.
- [ ] **Step 2: Add `Write`** to the tools of every editing agent (`compose-performance-auditor` stays read-only).
- [ ] **Step 3: Fix LAN-rule contradictions.** Run: `grep -n -i -E "INTERNET|okhttp|no network|network call"
  .claude/agents/*.md`. For each hit that bans network use outright, rewrite it to "no network code outside
  `:core:sync`". "Offline"/"local" lines describing that module's own work stay.
- [ ] **Step 4: Verify.** Re-run the Task 1 step 4 script over all agent files. Expected: 20 names, every description
  contains "Use proactively", all parse.

### Task 4: `CLAUDE.md` Agents section

**Files:**
- Modify: `CLAUDE.md` § "Agent ↔ Module Ownership (quick map)"

- [ ] **Step 1: Add the section** "Agents: who to dispatch when" before the quick map, with the five steps from the
  spec's design § `CLAUDE.md` verbatim in meaning, plus: plan executions dispatch these agents as implementers, not
  `general-purpose`; agents report and never commit; check their claims against build and test output.
- [ ] **Step 2: Update the quick map:** add `:core:sync` and unowned modules → `kotlin-developer`; failing builds →
  `gradle-build-fixer`; running tests → `test-runner`. Read the map against the new section: no module with two
  owners.
- [ ] **Step 3: Consumer audit.** Run: `grep -rn -E "code-reviewer|test-writer|general-purpose" .claude/skills
  .claude/rules .claude/commands`. Each hit that now names the wrong agent or the old reviewer behaviour is fixed
  (rules) or listed for the user (skills are sources; a skill edit needs the user's go).

### Task 5: Vault (dispatch `vault-keeper`)

- [ ] **Step 1: Dispatch `vault-keeper`** (its first real run) with: the changed files (Tasks 1–4), the spec and plan
  paths, and the entity list: [[Agents]] table; new notes `kotlin-developer`, `gradle-build-fixer`, `test-runner` in
  `docs/03 Modules/Agents/`; [[code-reviewer]], [[test-writer]] notes; [[Ownership map]] (`:core:sync` →
  `kotlin-developer`; `docs/` → `vault-keeper`); a decision "Lifecycle agents beside module owners"; [[Timeline]];
  [[Backlog]] (close "Agent tools", the two drift items, "vault-keeper first real run" with its result; add "slim the
  module agents' bodies"); the specs and plans folder indexes if they list files.
- [ ] **Step 2: Check its work** against `git diff --stat docs` and its report: every entity maps to a note; every new
  `[[link]]` resolves. Record whether its `skills:` preload loaded.

### Task 6: Smoke dispatches

- [ ] **Step 1: Dispatchability.** Dispatch `test-runner` on `:core:sync` (`./gradlew :core:sync:testDebugUnitTest`).
  Expected: it runs and reports the result line. If the Agent tool rejects the type, report "new agents need a session
  restart" and stop this task.
- [ ] **Step 2: Description overlap.** For four sample requests ("the build fails on detekt", "add tests for X", "the
  tests fail", "review this branch"), read the descriptions and name the one agent each matches; any request matching
  two is a description fix.
- [ ] **Step 3: `code-reviewer`** on the uncommitted agent and `CLAUDE.md` changes. Expected: findings or "no findings"
  with what it checked; it does not flag `:core:sync` network code.
- [ ] **Step 4: `gradle-build-fixer`** on a green build: `./gradlew spotlessCheck detekt checkNoNetwork`. Expected:
  exits 0, nothing to fix, report in the required shape.
