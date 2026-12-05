---
type: concept
summary: "Every change passes five stages, each with a named agent: write, fix the build, test, review, record in the vault."
aliases: ["Agents: who to dispatch when", "lifecycle agents", "ADR-031"]
tags: [agents, process]
sources: ["[[sources/claude-md]]", "[[sources/kotlin-developer-definition]]", "[[sources/gradle-build-fixer-definition]]", "[[sources/test-runner-definition]]", "[[sources/code-reviewer-definition]]", "[[sources/test-writer-definition]]", "[[sources/module-agent-definitions]]", "[[sources/vault-keeper-definition]]"]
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

Why: before this, subagents were rarely dispatched (`general-purpose` did most plan work), only vault-keeper could
write files, code-reviewer flagged tag sync's own network code as critical, and nothing owned build failures, test
runs or [[module-core-sync]].

## Related
[[claude-md]], [[agent-module-ownership]], [[module-agent-definitions]], [[agent-kotlin-developer]],
[[agent-gradle-build-fixer]], [[agent-test-writer]], [[agent-test-runner]], [[agent-code-reviewer]],
[[agent-vault-keeper]], [[knowledge-vault]], [[offline-privacy-architecture]]

## Disagreements & open questions
- Resolved 2026-12-05 (`31aa0d8`): `release-build` now names [[agent-test-runner]] and [[agent-gradle-build-fixer]];
  `setup-static-analysis` calls the network rule [[agent-code-reviewer]]'s privacy lens; `setup-modularization`'s
  ownership table has the `:core:sync`, `:core:tagio`, kotlin-developer and lifecycle rows; and
  `.claude/rules/kotlin-style.md`'s checklist allows network code in [[module-core-sync]] only, under the release
  allowlists ([[offline-privacy-architecture]]).
- Open: the module graph in `setup-modularization` still has no `:core:sync` or `:core:tagio` node.
