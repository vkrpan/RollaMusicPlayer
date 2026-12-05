# Lifecycle agents beside the module owners — design

Date: 2026-12-05. Status: approved by the user 2026-12-05. Size: small (agent files, `CLAUDE.md`, vault notes; no
app code).

## Intent

Every change to RollaMusicPlayer passes the same stages: write Kotlin, keep the build green, test, review, record it in
the vault. The user wants a named agent for each stage, dispatched at the right moment, the way AFE and YPS were set up
on 2026-12-02 (`csharp-developer`, `dotnet-build-fixer`, `test-runner`, `code-reviewer`, `vault-keeper`, plus an
"Agents" section in their `CLAUDE.md` that names the agent for each step).

Each agent follows the user's three instructions:
1. A short, action-oriented `description` with "use proactively" and its trigger; the steps live in the body, which
   loads only when the agent runs.
2. The main session names the agent in the dispatch.
3. `CLAUDE.md` records which agent handles which step.

## What exists (recon, 2026-12-05)

- 17 agents in `.claude/agents/`, all module or area owners. Their descriptions say what they own, never when to use
  them, and none says "use proactively". Several bodies are long generic tutorials (`audio-engineer.md` 1574 lines,
  `compose-animation-agent.md` 1379, `compose-performance-auditor.md` 1091; `wc -l`).
- They are barely dispatched: across `docs/08 Project/History/ledgers/` the agent names found are `general-purpose` ×6
  and `code-reviewer` ×1 (grep). Plan executions dispatch `general-purpose` implementers.
- Only `vault-keeper` has the Write tool; the others make a file with `touch` then Edit (Backlog "Agent tools").
- `code-reviewer.md` is wrong against a binding rule: lines 28, 51–52, 62 flag any HTTP client or the `INTERNET`
  permission as CRITICAL. Since 2026-11-15 the rule is [[Privacy first, LAN sync only]]: `INTERNET` and the platform
  `HttpsURLConnection` are allowed in `:core:sync`.
- 12 agent files mention offline/network rules (`grep -l -iE "INTERNET|no network|offline"`); some may contradict the
  LAN sync rule in the same way.
- No agent fixes a failing build. The gates are the pre-commit hook `./gradlew spotlessCheck detekt checkNoNetwork`
  (`config/git-hooks/pre-commit`) and the release checks `checkReleaseManifestPermissions` and
  `checkReleaseNetworkLibraries` (`app/build.gradle.kts`).
- No agent runs tests and triages failures; `test-writer` writes tests.
- `:core:sync` has no owner agent (Backlog drift item).
- `vault-keeper` is already in the AFE shape and preloads `obsidian:obsidian-markdown`; it has never been dispatched.

## Goals

- One agent per lifecycle stage, each with a trigger the main session can't miss.
- A `CLAUDE.md` "Agents" section naming the agent for each step, including plan executions.
- `code-reviewer` correct against the current binding rules.
- Module agents keep their specialism and gain descriptions that say when to use them.

## Non-goals

- Rewriting the module agents' bodies (option 2, rejected). A Backlog item records that they are long.
- Hooks that force a dispatch. `CLAUDE.md` is the nudge, as in AFE and YPS.
- The NTK hub and the other systems: nothing they consume changes.

## Anti-goals

- Two agents whose descriptions both match the same request (the reason option 3 was rejected).
- An agent that commits, pushes, or acts on the phone outside [[Device safety]].

## Approaches (user picked 1)

1. **Lifecycle agents plus module specialists.** New general agents cover writing, building and testing; module
   agents take work inside their own module; trim their descriptions; fix `code-reviewer`. Chosen: it keeps the
   specialist knowledge and adds the missing stages, with the smallest rewrite.
2. **Lifecycle agents only.** Retire the module agents and move their knowledge into rules and skills. Fewest agents,
   but the biggest rewrite.
3. **Add the new agents and leave the old ones as they are.** Cheapest, but overlapping descriptions blur the choice.

## Design

### New agents (all `model: opus`, per [[Subagents run on Opus]])

| Agent | Description trigger | Tools |
|---|---|---|
| `kotlin-developer` | Writing or changing Kotlin that spans modules or sits in a module with no owner (`:core:sync`, `:core:common`, `:app` outside navigation). Use proactively for any implementation task, including plan tasks, that no module agent owns. | Read, Edit, Write, Grep, Glob, Bash |
| `gradle-build-fixer` | A Gradle build, KSP/Room, Spotless, detekt, `checkNoNetwork` or a release check fails. Use proactively the moment one fails, before other work continues. | Read, Edit, Write, Grep, Glob, Bash |
| `test-runner` | Run the JVM tests for what changed, triage failures, and fix the test or report the product bug; device tests on the Motorola only when the main session asks. Use proactively after every code change and whenever a test fails. | Read, Edit, Write, Grep, Glob, Bash |

Each body: what to read first (the `.claude/rules`, the vault Rules index), steps, the project's exact commands, rules
(fix the cause; no `@Suppress`, detekt-baseline entry or skipped test without the main session's approval; never
`sed -i`; Device safety for any `adb`), "Done when" with the exact commands that must exit 0, and a report ending
`Cross-system impact: none` or the list. Agents report and never commit.

### Changed agents

- `code-reviewer`: rewritten in the AFE shape. Read-only. Use proactively when a change is complete, before every
  commit or merge, and at the end of each plan task. Checks against the `.claude/rules`, the vault Rules, the spec or
  plan, [[Module dependency direction]] and [[Privacy first, LAN sync only]] (network code only in `:core:sync`).
  Severity follows the binding rules. Findings with `path:line`.
- `test-writer`: description trimmed to "write new tests for new or changed behaviour"; the body is fixed only where
  it contradicts the code (the test libraries in use: JUnit, MockK, Turbine, Robolectric; `libs.versions.toml`).
- The other 15 module agents: the description is rewritten to "Use for <work> in <module>" with its trigger. The body
  changes only where it contradicts a binding rule (the LAN sync rule above).
- Every agent that edits gains the Write tool (closes the Backlog "Agent tools" item).
- `vault-keeper`: unchanged.

### `CLAUDE.md` "Agents" section (replaces the ownership quick map's role as the dispatch guide)

Delegate by name at these points of every change:
1. Writing or changing Kotlin → the module agent when the change sits in one owned module (map below), otherwise
   `kotlin-developer`. A one-file edit you may make yourself; steps 3 to 5 still apply. Plan executions dispatch these
   agents as implementers, not `general-purpose`.
2. A Gradle task fails → `gradle-build-fixer`, before anything else continues.
3. New behaviour needs tests → `test-writer`; after the change, and whenever a test fails → `test-runner`.
4. A change is complete → `code-reviewer`, before every commit or merge.
5. Before reporting the task done → `vault-keeper`, with the changed files and the entities the agents reported.

Agents report and never commit; check their claims against the build and test output. The quick ownership map stays,
with `:core:sync` → `kotlin-developer` added.

### Vault

[[Agents]] table and one note per new agent; [[code-reviewer]] and [[test-writer]] notes; [[Ownership map]]
(`:core:sync` → `kotlin-developer`, the `docs/` → `vault-keeper` row); a decision note "Lifecycle agents beside module
owners"; [[Timeline]]; [[Backlog]] (close "Agent tools" and the two drift items, add "slim the module agents' bodies").
The LLM wiki is re-ingested only if the user asks (`.claude/agents` is one of its sources).

## Left to the builder

The exact wording of each body, and which stale lines the module-agent grep turns up.

## Not committed

[[Commits are user-triggered]]: this spec and the work stay uncommitted until the user asks.
