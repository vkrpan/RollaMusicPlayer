---
type: source
summary: "The code-reviewer agent definition: a read-only review of a finished change through nine lenses, with a verdict."
aliases: [".claude/agents/code-reviewer.md", "code-reviewer definition"]
tags: [source, agents, review]
sources: []
updated: 2026-12-05
---
# Source: .claude/agents/code-reviewer.md

The code-reviewer agent definition: a read-only review of a finished change through nine lenses, with a verdict.

**What it covers:** the subagent [[agent-code-reviewer]], rewritten on 2026-12-05: frontmatter (`model: opus`, tools
Read, Grep, Glob, Bash), scope, steps, lenses, completion criterion and report format.

**Key decisions it records:**
- Read-only: Bash for `git` and read-only Gradle tasks; the main session applies fixes.
- Default range: the uncommitted changes, or `HEAD~1..HEAD` on a clean tree; never a long-lived branch against `main`.
  It states the range it used and reads every changed file and the callers of every changed member.
- Lenses: spec; correctness; module graph ([[multi-module-architecture]]); privacy, LAN sync only (network code only
  under `core/sync/src/`, `INTERNET` and `HttpsURLConnection` allowed there; [[offline-privacy-architecture]],
  [[module-core-sync]]); UI (tokens, kit, `RollaIcons`, "Tracks" on screen; [[one-ui-design-system]],
  [[song-not-track]]); data safety (Room migrations with schema and test, `ROLLA_TAGS` writes keep other frames;
  [[module-core-database]], [[custom-tags]]); tests; Device safety; docs (vault notes updated or listed for
  [[agent-vault-keeper]]); contracts with AFE and YPS (the NTK hub's Subagent Protocol).
- Each finding is confirmed with a concrete failure scenario; a breach of a binding rule is at least Important.
- Report: verdict first (ready, ready after fixes, not ready), then `[Critical|Important|Minor] path:line` findings,
  then `Cross-system impact`.

## Mentions
[[agent-code-reviewer]], [[agent-lifecycle]], [[multi-module-architecture]], [[offline-privacy-architecture]],
[[module-core-sync]], [[one-ui-design-system]], [[song-not-track]], [[module-core-database]], [[custom-tags]],
[[agent-vault-keeper]], [[core-model-governance]]

## Related
[[agent-code-reviewer]], [[agent-lifecycle]], [[claude-md]]
