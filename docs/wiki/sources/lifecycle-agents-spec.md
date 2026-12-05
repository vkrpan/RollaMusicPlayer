---
type: source
summary: "The approved design for lifecycle agents beside the module owners: why (recon of 17 agents), three approaches with option 1 chosen, the new and changed agents, and CLAUDE.md's dispatch section."
aliases: ["2026-12-05-lifecycle-agents-design", "lifecycle agents design"]
tags: [source, agents, spec]
sources: []
updated: 2026-12-05
---
# Lifecycle agents — design

The approved design for lifecycle agents beside the module owners: why (recon of 17 agents), three approaches with
option 1 chosen, the new and changed agents, and CLAUDE.md's dispatch section.

Raw source: `docs/superpowers/specs/2026-12-05-lifecycle-agents-design.md`; approved by the user 2026-12-05; size
small (agent files, `CLAUDE.md`, vault notes, no app code). Implemented by [[lifecycle-agents-plan]] and committed as
`2d94892`; the result is the [[agent-lifecycle]].

**Intent:** every change passes the same stages (write Kotlin, keep the build green, test, review, record in the vault),
and the user wants a named agent for each, dispatched at the right moment, the way AFE and YPS were set up on
2026-12-02. Three instructions shape each agent: a short action-oriented description with "use proactively" and its
trigger (the steps live in the body, which loads only on dispatch); the main session names the agent in the dispatch;
`CLAUDE.md` records which agent handles which step.

**Recon (2026-12-05):**
- 17 agents, all module or area owners; their descriptions said what they own, never when to use them, and none said
  "use proactively". Several bodies were long generic tutorials (`audio-engineer.md` 1574 lines).
- They were barely dispatched: the plan ledgers name `general-purpose` six times and `code-reviewer` once.
- Only vault-keeper had the Write tool.
- `code-reviewer.md` flagged any HTTP client or `INTERNET` as CRITICAL, against "privacy first, LAN sync only"
  ([[offline-privacy-architecture]]); 12 agent files mentioned offline or network rules.
- No agent fixed a failing build or ran and triaged tests; [[module-core-sync]] had no owner.

**Goals:** one agent per stage with a trigger the main session can't miss; a `CLAUDE.md` section naming the agent for
each step, plan executions included; `code-reviewer` correct against the binding rules; module agents keep their
specialism and gain "when to use" descriptions.

**Non-goals:** rewriting the module agents' bodies (a Backlog item instead); hooks that force a dispatch (`CLAUDE.md`
is the nudge); the NTK hub and the other systems.

**Anti-goals:** two agents whose descriptions both match one request; an agent that commits, pushes or acts on the
phone outside the Device safety rule.

**Approaches (the user picked 1):**
1. Lifecycle agents plus module specialists: new general agents for writing, building and testing; module agents keep
   work inside their module; trimmed descriptions; `code-reviewer` fixed. Chosen: keeps the specialist knowledge, adds
   the missing stages, smallest rewrite.
2. Lifecycle agents only, the module agents' knowledge moved into rules and skills. Rejected: the biggest rewrite.
3. Add the new agents and leave the old ones. Rejected: overlapping descriptions blur the choice.

**Design:** three new agents on Opus with full edit tools, [[agent-kotlin-developer]], [[agent-gradle-build-fixer]]
and [[agent-test-runner]] (each body: read first, steps, rules, "Done when", a report ending in the cross-system
impact; agents never commit); [[agent-code-reviewer]] rewritten in the AFE shape; [[agent-test-writer]] trimmed;
the module agents' descriptions rewritten and Write added to every editing agent ([[module-agent-definitions]]);
[[agent-vault-keeper]] unchanged. `CLAUDE.md` gains "Agents: who to dispatch when" with five steps; the quick map
stays, with `:core:sync` → kotlin-developer ([[agent-module-ownership]]). Vault notes and a decision note "Lifecycle
agents beside module owners" follow ([[knowledge-vault]]).

## Mentions
[[agent-lifecycle]], [[agent-module-ownership]], [[module-agent-definitions]], [[agent-kotlin-developer]],
[[agent-gradle-build-fixer]], [[agent-test-runner]], [[agent-code-reviewer]], [[agent-test-writer]],
[[agent-vault-keeper]], [[module-core-sync]], [[module-core-common]], [[module-app]], [[offline-privacy-architecture]],
[[knowledge-vault]], [[claude-md]], [[llm-wiki]]

## Related
[[lifecycle-agents-plan]], [[agent-lifecycle]], [[claude-md]]

## Disagreements & open questions
- The spec gives kotlin-developer "`:app` outside navigation". What shipped is narrower: work spanning modules,
  [[module-core-sync]] and [[module-core-common]]; an `:app` file goes to its row's owner, and only a file no row names
  falls to kotlin-developer ([[agent-module-ownership]], `.claude/agents/kotlin-developer.md`). Code wins.
- The spec's step 3 reads "New behaviour needs tests → test-writer". What shipped: implementing agents write their own
  tests first; test-writer takes test-only tasks and behaviour that landed without a test (the final review's
  overlap finding; [[claude-md]], [[agent-test-writer]]).
- The spec's module-agent description form, "Use for <work> in <module>", shipped as "Implements … Use proactively …";
  all 20 descriptions contain "Use proactively", so the intent holds.
- The equalizer split (equalizer-agent for state and logic, ui-builder for layout-only changes) is not in the spec; the
  final review added it ([[module-feature-equalizer]]).
