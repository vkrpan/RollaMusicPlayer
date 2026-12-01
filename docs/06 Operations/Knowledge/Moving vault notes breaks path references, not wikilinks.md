---
type: knowledge
status: active
date: 2026-12-01
source: "vault restructure 2026-11-13 (e74f510); skill observation #29, declined as a skill in the 2026-12-01 review"
tags: [vault, obsidian, tooling]
related: ["[[Knowledge]]", "[[Numbered vault structure]]", "[[Edit files with Write and Edit, not the shell]]"]
---

# Moving vault notes breaks path references, not wikilinks

**Symptom:** after notes or folders move, a hook writes into a folder that no longer exists, a documented `grep`
finds nothing, or a plugin opens an empty folder. Obsidian itself shows no broken links.

**Cause:** `[[wikilinks]]` resolve by file name, so they survive any move that keeps the name. Path references do
not: they live in `CLAUDE.md`, hooks (`.claude/hooks/`), slash-command docs, skills, KDoc comments and plugin settings
that are relative to the vault root (the LLM-wiki plugin's `wikiFolder`, templates, attachments, exclusion filters),
and in `.gitignore`. Obsidian rewrites links only for renames made inside Obsidian.

**Fix, for the next move:**
- Before moving, grep every old folder path across the whole repository, not just `docs/`.
- Move with `git mv`, keep file names, and rewrite only the paths. A renamed note (`Home` to `00 Home`) needs its
  links rewritten too.
- Leave archival records as written: ledgers, compaction summaries, specs, plans and generated wiki pages.
- Rewrite live files with Edit, or with a byte-preserving Python script (the checkout is CRLF).
- When the vault root moves, update the vault-relative plugin settings and `.gitignore`.
- Quote paths with spaces in every documented command.
- Verify with a script that every wikilink resolves to a file. In 2026-11, 1955 links were checked and the only 5
  unresolved ones were examples in backticks. Then compile-check the hooks.
