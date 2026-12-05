---
type: agent
status: active
date: 2026-12-02
source: ".claude/agents/vault-keeper.md; user, 2026-12-02: agents for code, builds, review, tests and \"maintenance of documentation considering obsidian vault skill\"; ruling the same day that the controller may dispatch it to write the vault"
model: opus
tags: [agent, vault]
related: ["[[Agents]]", "[[Record knowledge in the vault]]", "[[Vault conventions]]", "[[Save compaction summaries to the vault]]"]
---

# vault-keeper

Writes the `docs/` vault after a change, and distils `to-distill` compaction notes.

- **Definition (source of truth):** `.claude/agents/vault-keeper.md`
- **Owns / works in:** `docs/`, except `docs/wiki/` (generated; [[Wiki pages are generated, never hand-edited]])
- **Dispatch:** by the controller, before it reports done any task that changed code or docs, with the changed files
  and the entities the coding agents reported; `model: opus` ([[Subagents run on Opus]]). Preloads the
  `obsidian:obsidian-markdown` skill. Lifecycle step 5 in `CLAUDE.md` § Agents: who to dispatch when
  ([[Lifecycle agents beside module owners]]). First real run 2026-12-05: the skill preload loaded and the vault-only
  scope held ([[Backlog]]).

**Hard rules from its definition:**
- Reads [[Vault conventions]], [[Record knowledge in the vault]], [[Document the project top-down]],
  [[Link Markdown notes with wikilinks]] and [[Keep docs honest]] before writing.
- Writes with the Write and Edit tools only ([[Edit files with Write and Edit, not the shell]]).
- Done when every changed entity maps to the notes it updated (or to "no note describes it" with the reason) and every
  new link resolves.
- `.claude/rules`, `.claude/agents`, `.claude/skills`, specs, plans, `CLAUDE.md`, the NTK hub and other systems' vaults:
  it reports stale lines, the controller edits them.
