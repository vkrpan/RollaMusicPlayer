---
type: agent
status: active
date: 2026-12-05
source: ".claude/agents/code-reviewer.md (rewritten 2026-12-05, spec [[2026-12-05-lifecycle-agents-design]])"
model: opus
tags: [agent, lifecycle, review]
related: ["[[Agents]]", "[[Lifecycle agents beside module owners]]", "[[core-model]]", "[[Privacy first, LAN sync only]]", "[[Module dependency direction]]"]
---

# code-reviewer

Reviews a finished change against its spec and the project's binding rules, and reports; the main session applies the
fixes. Read-only: Read, Grep, Glob, and Bash for `git` and read-only Gradle tasks only.

- **Definition (source of truth):** `.claude/agents/code-reviewer.md`
- **Owns / works in:** no module. It is the required reviewer of the [[core-model]] shared contract
  ([[Ownership map]]); [[core-common]] moved to [[kotlin-developer]] on 2026-12-05.
- **Dispatch:** lifecycle step 4 in `CLAUDE.md` § Agents: who to dispatch when, before every commit or merge and at
  the end of each plan task; `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator
  verifies.

**What it checks** (default range `git diff main...HEAD` plus the uncommitted changes; every changed file read in full,
with the callers of every changed member):
- **Spec:** every requirement of the task met, nothing outside it added. The spec wins over the plan.
- **Correctness:** null and empty inputs, cancellation, scopes and dispatchers, lifecycle, resources released, races
  between the scan, playback and the UI.
- **Module graph:** [[Module dependency direction]].
- **Privacy:** [[Privacy first, LAN sync only]]: network code only under `core/sync/src/`, permissions and network
  libraries only on the allowlists in `app/build.gradle.kts`. `INTERNET` and `HttpsURLConnection` inside [[core-sync]]
  are allowed (the old definition flagged them as Critical; fixed 2026-12-05).
- **UI:** [[Build UI from tokens and the kit]], `RollaIcons`, touch targets, content descriptions,
  [[Song in code, Tracks on screen]].
- **Data safety:** a Room change carries a migration, its exported schema and a migration test; `ROLLA_TAGS` writes keep
  other frames; scoped-storage consent before a write.
- **Tests:** new behaviour has a test that fails without the change; no weakened or ignored assertion.
- **Docs:** the vault notes for the changed entities are updated or listed for [[vault-keeper]].
- **Contracts:** a change to what AFE or YPS consume follows the NTK hub's Subagent Protocol § Changing a contract.

**Hard rules from its definition:**
- Each finding is confirmed in the code with a concrete failure scenario before it is reported.
- A breach of a binding rule is at least Important, whatever its runtime cost.
- Report: the verdict first (ready, ready after fixes, not ready), then `[Critical|Important|Minor] path:line — defect.
  Rule or spec line. Scenario. Fix.`, then `Cross-system impact: none` or the list. Defects only, no praise or nits.
