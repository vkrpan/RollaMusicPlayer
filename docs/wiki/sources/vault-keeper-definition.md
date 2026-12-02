---
type: source
summary: "The vault-keeper agent definition: writes the docs/ vault after a change and distils compaction notes."
aliases: [".claude/agents/vault-keeper.md", "vault-keeper definition"]
tags: [source, agents, vault]
sources: []
updated: 2026-12-02
---
# Source: .claude/agents/vault-keeper.md

The vault-keeper agent definition: writes the docs/ vault after a change and distils compaction notes.

**What it covers:** the Claude Code subagent [[agent-vault-keeper]] (added 2026-12-02): its frontmatter (`model: opus`,
tools Read, Edit, Write, Grep, Glob, Bash, the preloaded `obsidian:obsidian-markdown` skill), the rule notes it reads
before writing, its two procedures (a change; `to-distill` compaction notes), its boundaries, its completion criterion
and its report format.

**Key decisions it records:**
- The main session dispatches it with the changed files (or a git range), what changed and why, and the entities the
  coding agents reported. It reads the diff itself; the reported list is only a starting point.
- It writes vault notes only, with the Write and Edit tools; a hook refuses shell writes to `.md`.
- `docs/wiki/` is out of bounds: wiki pages change only through `/wiki-ingest`, `/wiki-query` and `/wiki-lint`
  ([[llm-wiki]]).
- `.claude/rules`, `.claude/agents`, `.claude/skills`, specs, plans, `CLAUDE.md`, the NTK hub and other systems' vaults
  are not its to edit: it lists stale lines in them for the main session.
- Done when every entity maps to the notes it updated (or "no note describes it", with the reason) and every new link
  resolves.

## Mentions
[[agent-vault-keeper]], [[knowledge-vault]], [[llm-wiki]], [[agent-module-ownership]], [[claude-md]]

## Related
[[agent-vault-keeper]], [[knowledge-vault]], [[claude-md]]
