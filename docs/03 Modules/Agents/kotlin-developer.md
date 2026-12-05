---
type: agent
status: active
date: 2026-12-05
source: ".claude/agents/kotlin-developer.md; spec [[2026-12-05-lifecycle-agents-design]]"
model: opus
tags: [agent, lifecycle]
related: ["[[Agents]]", "[[Lifecycle agents beside module owners]]", "[[core-sync]]", "[[core-common]]", "[[app]]", "[[Ownership map]]"]
---

# kotlin-developer

Implements or changes Kotlin that spans modules or sits in a module with no owner agent: [[core-sync]] and
[[core-common]]. Work inside one owned module, or one owned file of the [[app]] shell, goes to that owner
([[Ownership map]]); an [[app]] file no row names falls to it (final review 2026-12-05 removed "[[app]] outside
navigation", which double-claimed `:app` ViewModels with [[viewmodel-architect]]).

- **Definition (source of truth):** `.claude/agents/kotlin-developer.md`
- **Owns / works in:** [[core-sync]], [[core-common]], [[app]] (outside the navigation graph), cross-module changes
- **Dispatch:** lifecycle step 1 in `CLAUDE.md` § Agents: who to dispatch when, plan tasks included (plan executions
  dispatch it, or the module agent, as the implementer instead of `general-purpose`); `model: opus`
  ([[Subagents run on Opus]]); its result is a draft the orchestrator verifies.

**Hard rules from its definition:**
- Reads the brief and its spec or plan (the spec wins), `kotlin-style.md` and `model-vocabulary.md`, and the vault
  [[Rules]] before coding.
- Writes the failing test first when behaviour changes and quotes the failure.
- Keeps [[Module dependency direction]]; network code only in [[core-sync]] ([[Privacy first, LAN sync only]]); UI from
  the tokens and kit only ([[Build UI from tokens and the kit]]).
- Edits with Edit and Write ([[Edit files with Write and Edit, not the shell]]); never commits; touches a phone only as
  [[Device safety]] allows.
- Done when each touched module's `testDebugUnitTest` (`:core:model:test`) and `spotlessCheck detekt checkNoNetwork`
  pass, result lines quoted. Hands a build failure to [[gradle-build-fixer]] and a test failure to [[test-runner]].
- Reports the vault entities it touched (for [[vault-keeper]]) and ends with `Cross-system impact: none` or the list.
