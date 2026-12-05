---
type: agent
status: active
source: ".claude/agents/ui-builder.md"
model: opus
tags: [agent]
related: ["[[Agents]]", "[[core-ui]]", "[[feature-library]]", "[[feature-search]]", "[[feature-player]]", "[[feature-playlists]]", "[[feature-settings]]", "[[feature-tageditor]]", "[[app]]"]
---

# ui-builder

Compose screens and components in `:core:ui` and `:feature:*`, strictly from tokens and the kit. Use proactively when a task adds or changes a screen, sheet, dialog or list row.
Has had the Write tool since 2026-12-05.

- **Definition (source of truth):** `.claude/agents/ui-builder.md`
- **Owns / works in:** [[core-ui]], [[feature-library]], [[feature-search]], [[feature-player]], [[feature-playlists]], [[feature-settings]], [[feature-tageditor]], [[app]]
- **Dispatch:** `model: opus` ([[Subagents run on Opus]]); its result is a draft the orchestrator verifies.

**Hard rules from its definition:**
- No network loading states. (Still true: tag sync shows only a "last synced" line and a pending-updates banner;
  [[Privacy first, LAN sync only]].)
