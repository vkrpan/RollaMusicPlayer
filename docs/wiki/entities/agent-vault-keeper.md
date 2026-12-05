---
type: entity
summary: "Subagent that keeps the docs/ vault true to the code after a change, and distils to-distill compaction notes."
aliases: ["vault-keeper"]
tags: [agent, vault]
sources: ["[[sources/vault-keeper-definition]]", "[[sources/claude-md]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# vault-keeper (agent)

Subagent that keeps the docs/ vault true to the code after a change, and distils to-distill compaction notes.

Defined in `.claude/agents/vault-keeper.md` ([[vault-keeper-definition]]); added 2026-12-02. It owns the authored
[[knowledge-vault]] (`docs/`, except `docs/wiki/`) in the [[agent-module-ownership]] quick map of [[claude-md]].

**When it runs:** the controller (main session) dispatches it before reporting done any task that changed code or
docs. Under the vault rule in [[claude-md]], subagents report the entities they touched and the controller writes the
vault, itself or through vault-keeper (user ruling, 2026-12-02). Since 2026-12-05 it is stage 5 of the
[[agent-lifecycle]]: dispatched with the changed files and the entities the other agents reported. It runs on Opus and
preloads the `obsidian:obsidian-markdown` skill.

**What it does:**
- **A change:** build the entity list from the diff (modules, features, screens, routes, tables, agents, rule files,
  decisions, open or closed work); grep the vault for each; update every note that mentions it (Features, Modules,
  Agents, Decisions, Rules, Knowledge plus Troubleshooting, Guides, Backlog, Roadmap, Known Issues, Timeline,
  Changelog); add new notes to their folder index; check every new link resolves.
- **Compaction notes:** distil each `to-distill` session note into its entity notes, set `status: distilled`, list the
  notes under "Distilled into".

**Boundaries:** writes only with Write and Edit. Never edits this wiki ([[llm-wiki]]), `.claude/*`, specs, plans,
`CLAUDE.md`, the NTK hub or another system's vault; it reports stale lines in them and the cross-system impact.

**Report:** a table of entity → notes updated, the stale source lines, and `Cross-system impact: none` or a list.

## Related
[[vault-keeper-definition]], [[knowledge-vault]], [[agent-module-ownership]], [[agent-lifecycle]], [[claude-md]],
[[llm-wiki]]
Vault: [[vault-keeper]], [[Agents]], [[Lifecycle agents beside module owners]], [[Record knowledge in the vault]], [[Save compaction summaries to the vault]]

## Disagreements & open questions
- Resolved 2026-12-05: its `skills:` preload worked on its first real dispatch (the lifecycle-agents change, Task 5 of
  [[lifecycle-agents-plan]]: 19 notes updated, 4 created). The spec left it unchanged ([[lifecycle-agents-spec]]).
