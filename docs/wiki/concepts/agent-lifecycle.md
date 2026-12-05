---
type: concept
summary: "Every change passes five stages, each with a named agent: write, fix the build, test, review, record in the vault."
aliases: ["Agents: who to dispatch when", "lifecycle agents", "ADR-031"]
tags: [agents, process]
sources: ["[[sources/claude-md]]", "[[sources/kotlin-developer-definition]]", "[[sources/gradle-build-fixer-definition]]", "[[sources/test-runner-definition]]", "[[sources/code-reviewer-definition]]", "[[sources/test-writer-definition]]", "[[sources/module-agent-definitions]]", "[[sources/vault-keeper-definition]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# Agent lifecycle

Every change passes five stages, each with a named agent: write, fix the build, test, review, record in the vault.

Set on 2026-12-05 (the vault's ADR-031, "Lifecycle agents beside module owners"; the user picked lifecycle agents
beside the existing module specialists). [[claude-md]] § "Agents: who to dispatch when" is the dispatch guide the main
session reads every turn:

1. **Write or change Kotlin:** the module's owner when the change sits in one owned module
   ([[agent-module-ownership]], [[module-agent-definitions]]), otherwise [[agent-kotlin-developer]] (cross-module work,
   [[module-core-sync]], [[module-core-common]]). The main session may make a one-file edit itself; stages 3 to 5 still
   apply. Plan executions dispatch these agents as implementers, not `general-purpose`.
2. **A Gradle task fails** (compile, KSP/Room, Spotless, detekt, `checkNoNetwork`, a release check):
   [[agent-gradle-build-fixer]], before anything else continues.
3. **Tests:** implementing agents write their own tests first. [[agent-test-writer]] takes test-only tasks and
   behaviour that landed without a test; [[agent-test-runner]] runs after every code change and whenever a test fails.
4. **The change is complete:** [[agent-code-reviewer]], before every commit or merge and at the end of each plan task.
5. **Before reporting done:** [[agent-vault-keeper]], with the changed files and the entities the agents reported
   ([[knowledge-vault]]).

Shared rules: agents report and never commit; the main session checks their claims against build and test output.
Every agent runs on Opus; every description says when to use it ("Use proactively when …") and keeps the details in
the body, which loads only on dispatch. Each report ends with `Cross-system impact: none` or the list, because the
`ROLLA_TAGS` field, the tag list file and the sync API are shared with AFE and YPS ([[custom-tags]]).

Why ([[lifecycle-agents-spec]]): before this, the 17 agents said what they own but never when to use them, subagents
were rarely dispatched (the plan ledgers name `general-purpose` six times and `code-reviewer` once), only vault-keeper
could write files, code-reviewer flagged tag sync's own network code as critical, and nothing owned build failures,
test runs or [[module-core-sync]]. AFE and YPS had been given the same shape on 2026-12-02.

**Approaches** (the user picked 1): (1) lifecycle agents beside the module specialists, the smallest rewrite that keeps
the specialist knowledge; (2) lifecycle agents only, the module agents folded into rules and skills, rejected as the
biggest rewrite; (3) the new agents beside untouched old ones, rejected because overlapping descriptions blur the
choice. **Non-goals:** rewriting the module agents' bodies (a vault Backlog item), hooks that force a dispatch, the NTK
hub. **Anti-goals:** two agents whose descriptions match one request; an agent that commits, pushes or acts on the
phone outside the Device safety rule.

**How it was built** ([[lifecycle-agents-plan]], commit `2d94892`): the new agents, the code-reviewer rewrite and the
description pass, then `CLAUDE.md`'s section, [[agent-vault-keeper]]'s first real dispatch, smoke dispatches, and a
fresh review of the whole change. That review narrowed the spec in three places: kotlin-developer lost "`:app` outside
navigation", test-writer lost "new behaviour needs tests" to the implementers' test-first step, and the equaliser
was split between equalizer-agent and ui-builder ([[module-feature-equalizer]]).

## Related
[[claude-md]], [[agent-module-ownership]], [[module-agent-definitions]], [[agent-kotlin-developer]],
[[agent-gradle-build-fixer]], [[agent-test-writer]], [[agent-test-runner]], [[agent-code-reviewer]],
[[agent-vault-keeper]], [[knowledge-vault]], [[offline-privacy-architecture]], [[lifecycle-agents-spec]],
[[lifecycle-agents-plan]]
Vault: [[Agents]], [[Lifecycle agents beside module owners]], [[Subagents run on Opus]]

## Disagreements & open questions
- Resolved 2026-12-05 (`31aa0d8`): `release-build` now names [[agent-test-runner]] and [[agent-gradle-build-fixer]];
  `setup-static-analysis` calls the network rule [[agent-code-reviewer]]'s privacy lens; `setup-modularization`'s
  ownership table has the `:core:sync`, `:core:tagio`, kotlin-developer and lifecycle rows; and
  `.claude/rules/kotlin-style.md`'s checklist allows network code in [[module-core-sync]] only, under the release
  allowlists ([[offline-privacy-architecture]]).
- Open: the module graph in `setup-modularization` still has no `:core:sync` or `:core:tagio` node.
