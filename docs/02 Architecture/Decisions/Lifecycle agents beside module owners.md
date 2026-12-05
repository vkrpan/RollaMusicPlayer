---
type: decision
adr: "ADR-031"
status: active
date: 2026-12-05
source: "user, 2026-12-05: agents for each stage of development (writing Kotlin, fixing build errors, code review, testing, vault maintenance), each with a short \"use proactively\" description, named in CLAUDE.md; picked option 1 of three. Spec [[2026-12-05-lifecycle-agents-design]], plan [[2026-12-05-lifecycle-agents]]"
tags: [agents, workflow]
related: ["[[Decisions]]", "[[Agents]]", "[[Ownership map]]", "[[kotlin-developer]]", "[[gradle-build-fixer]]", "[[test-runner]]", "[[test-writer]]", "[[code-reviewer]]", "[[vault-keeper]]", "[[Subagents run on Opus]]"]
---

# Lifecycle agents beside module owners

**Context:** the 17 project agents in `.claude/agents/` were all module or area owners. Their descriptions said what
they owned, never when to use them, so they were barely dispatched (plan executions used `general-purpose`
implementers). No agent fixed a failing build or ran and triaged tests, [[core-sync]] had no owner, only
[[vault-keeper]] had the Write tool, and [[code-reviewer]] flagged `INTERNET` and `HttpsURLConnection` as Critical
against [[Privacy first, LAN sync only]]. AFE and YPS had been given one agent per lifecycle stage on 2026-12-02.

**Decision:** add lifecycle agents beside the module owners. Every change passes five stages, each with a named agent,
and `CLAUDE.md` § Agents: who to dispatch when names them:
1. Write Kotlin: the module agent when the change sits in one owned module, otherwise the new [[kotlin-developer]]
   (cross-module work, [[core-sync]], [[core-common]]). Plan executions dispatch these as
   implementers, not `general-purpose`.
2. A Gradle task fails: the new [[gradle-build-fixer]].
3. Tests: [[test-writer]] (now only writes new tests) and the new [[test-runner]] (runs and triages).
4. Review: [[code-reviewer]], rewritten in the AFE shape and correct against the LAN sync rule.
5. Record: [[vault-keeper]], unchanged.

The module agents keep their bodies; their descriptions become "Use for X in module Y. Use proactively when…", every
agent that edits gains the Write tool, and each module agent's file opens with a precedence note (`CLAUDE.md`,
`.claude/rules/` and the vault [[Rules]] win over the body) and the done-when and report contract.

**Why:** it keeps the specialist knowledge in the module agents and adds the missing stages, with the smallest rewrite.

**Rules out:**
- **Option 2, lifecycle agents only** (retire the module agents and move their knowledge into rules and skills): the
  fewest agents, but the biggest rewrite.
- **Option 3, add the new agents and leave the old ones as they are:** the cheapest, but the old descriptions overlap
  the new ones, which blurs which agent a request goes to.
- Hooks that force a dispatch: `CLAUDE.md` is the nudge, as in AFE and YPS.

**Consequences:**
- The module agents' bodies stay long, generic and partly stale (old `app/src/main/java/...` paths); the precedence
  note is the stopgap ([[Backlog]] "Slim the module agents' bodies").
- [[core-common]] moved from [[code-reviewer]] to [[kotlin-developer]]; code-reviewer stays the required reviewer of the
  [[core-model]] shared contract.
