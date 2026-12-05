---
type: index
tags: [index, agents]
related: ["[[00 Home]]", "[[Ownership map]]", "[[Subagents run on Opus]]", "[[Lifecycle agents beside module owners]]"]
---

# Agents

The project's subagents, defined in `.claude/agents/` (the definitions stay there; the harness loads them). Path-level
ownership and required reviewers: [[Ownership map]]. Every dispatch uses `model: opus` ([[Subagents run on Opus]]).
Plugin agents used alongside them: Explore, the superpowers code reviewer. Plan executions dispatch the project agents
below as implementers, not `general-purpose` (since 2026-12-05).

## When to dispatch (lifecycle)

Since 2026-12-05 every change passes five stages, each with a named agent ([[Lifecycle agents beside module owners]];
the dispatch guide is `CLAUDE.md` § Agents: who to dispatch when):

1. **Write or change Kotlin:** the module agent when the change sits in one owned module, otherwise
   [[kotlin-developer]]. The main session may make a one-file edit itself; steps 3 to 5 still apply.
2. **A Gradle task fails:** [[gradle-build-fixer]], before anything else continues.
3. **Tests:** implementing agents write their own tests first; [[test-writer]] for test-only tasks and behaviour that
   landed untested; [[test-runner]] after every code change and whenever a test fails.
4. **The change is complete:** [[code-reviewer]], before every commit or merge and at the end of each plan task.
5. **Before reporting done:** [[vault-keeper]], with the changed files and the entities the agents reported.

Agents report and never commit. Every description says when to use the agent ("Use proactively when…"). Every agent
that edits has the Write tool; [[code-reviewer]] and [[compose-performance-auditor]] are read-only. Each module agent's
file opens with a precedence note: `CLAUDE.md`, `.claude/rules/` and the vault [[Rules]] win over its body, which
predates the multi-module layout and the LAN sync rule; before reporting done it runs the touched modules' tests and
`spotlessCheck detekt checkNoNetwork`, lists the vault entities it touched and ends with `Cross-system impact`.

## Lifecycle agents

| Agent | Stage | Modules |
|---|---|---|
| [[kotlin-developer]] | write | [[core-sync]], [[core-common]], cross-module work, an [[app]] file no [[Ownership map]] row names |
| [[gradle-build-fixer]] | build | — (a failing Gradle task) |
| [[test-writer]] | test (write) | [[core-testing]] |
| [[test-runner]] | test (run, triage) | — (the touched modules' tests) |
| [[code-reviewer]] | review | — (read-only; required reviewer of [[core-model]]) |
| [[vault-keeper]] | record | — (the `docs/` vault, not `docs/wiki/`) |

## Module agents

| Agent | Modules |
|---|---|
| [[audio-engineer]] | [[core-media]] |
| [[build-tooling-agent]] | [[build-logic]], [[baselineprofile]], [[app]] (intended build changes) |
| [[compose-animation-agent]] | [[feature-player]], motion on any screen |
| [[compose-performance-auditor]] | — (read-only recomposition audits) |
| [[data-layer-agent]] | [[core-database]], [[core-datastore]], [[core-data]] repositories |
| [[equalizer-agent]] | [[core-media]] (the effect), [[feature-equalizer]] (state and logic; layout-only changes → [[ui-builder]]) |
| [[m3-design-system-agent]] | [[core-designsystem]] |
| [[media-scanning-agent]] | [[core-data]] scanner |
| [[navigation-agent]] | [[app]] (the graph) |
| [[permissions-agent]] | [[core-permissions]] |
| [[tag-editor-agent]] | [[core-tagio]], [[feature-tageditor]] |
| [[ui-builder]] | [[core-ui]], [[feature-library]], [[feature-search]], [[feature-player]], [[feature-playlists]], [[feature-settings]], [[feature-tageditor]], [[app]] |
| [[viewmodel-architect]] | [[feature-library]], [[feature-search]], [[feature-player]], [[feature-playlists]], [[feature-settings]], [[app]] ViewModels |
| [[widget-agent]] | [[feature-widget]] |
