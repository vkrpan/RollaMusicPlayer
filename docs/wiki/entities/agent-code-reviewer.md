---
type: entity
summary: "Read-only subagent that reviews a finished change against its spec and the binding rules, before every commit or merge."
aliases: ["code-reviewer"]
tags: [agent, review]
sources: ["[[sources/code-reviewer-definition]]", "[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# code-reviewer (agent)

Read-only subagent that reviews a finished change against its spec and the binding rules, before every commit or merge.

Defined in `.claude/agents/code-reviewer.md` ([[code-reviewer-definition]]); rewritten 2026-12-05 as stage 4 of the
[[agent-lifecycle]].

**When it runs:** before every commit or merge, and at the end of each plan task. It is also the required reviewer of
[[module-core-model]] changes ([[core-model-governance]]) and a reviewer on every path in [[agent-module-ownership]].

**What it does:** reviews the range it is given (default: the uncommitted changes, or the last commit on a clean tree)
through nine lenses: spec, correctness, module graph ([[multi-module-architecture]]), privacy with LAN sync only
([[offline-privacy-architecture]]; network code inside [[module-core-sync]] is allowed), UI tokens and copy
([[one-ui-design-system]], [[song-not-track]]), data safety, tests, Device safety, docs, and contracts with AFE and YPS.
Each finding needs a confirmed failure scenario; a binding-rule breach is at least Important. The spec called it
read-only; the plan gave it Bash for `git` only, a recorded deviation ([[lifecycle-agents-plan]] Task 2).

**Report:** verdict first (ready, ready after fixes, not ready), then `[Critical|Important|Minor] path:line` findings,
then `Cross-system impact`. Uses Bash only for `git` and read-only Gradle; never edits.

**History:** before 2026-12-05 it flagged any `INTERNET` permission or OkHttp as critical, which contradicted tag sync,
and it owned [[module-core-common]]; that module is now [[agent-kotlin-developer]]'s. The rewrite followed the AFE
shape ([[lifecycle-agents-spec]]). Its first run under the new
definition was the final review of the lifecycle change itself (3 Important, 8 Minor findings, all but one fixed).

## Related
[[code-reviewer-definition]], [[agent-lifecycle]], [[core-model-governance]], [[agent-module-ownership]],
[[offline-privacy-architecture]], [[claude-md]], [[lifecycle-agents-spec]]
Vault: [[code-reviewer]], [[Agents]], [[Lifecycle agents beside module owners]]
