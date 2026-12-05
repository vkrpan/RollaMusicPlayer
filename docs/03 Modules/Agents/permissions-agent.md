---
type: agent
status: active
source: ".claude/agents/permissions-agent.md"
model: opus
tags: [agent]
related: ["[[Agents]]", "[[core-permissions]]"]
---

# permissions-agent

The runtime media-permission flow and gate. Storage only.

- **Definition (source of truth):** `.claude/agents/permissions-agent.md`
- **Owns / works in:** [[core-permissions]]
- **Dispatch:** `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator verifies.

**Hard rules from its definition:**
- Always show a rationale before the system dialog on first ask.
- The gate asks for exactly one runtime permission, audio read. Never request a write permission (tag writes ask at the
  point of use) or any permission outside the release allowlist in `app/build.gradle.kts`. `INTERNET` and
  `ACCESS_NETWORK_STATE` are install-time, for LAN tag sync in [[core-sync]]; POST_NOTIFICATIONS is asked after a
  pairing, outside this gate ([[Privacy first, LAN sync only]],
  [[The app asks for notification permission after pairing]]; definition updated 2026-12-05).
