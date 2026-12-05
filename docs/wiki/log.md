---
type: log
summary: "Append-only record of every ingest, query and lint."
updated: 2026-11-09
---

# Wiki log

## [2026-11-09] ingest | CLAUDE.md
- Created: [[claude-md]]; entities [[module-app]], [[module-baselineprofile]], [[module-build-logic]], [[module-core-common]], [[module-core-data]], [[module-core-database]], [[module-core-datastore]], [[module-core-designsystem]], [[module-core-media]], [[module-core-model]], [[module-core-permissions]], [[module-core-testing]], [[module-core-ui]], [[module-feature-equalizer]], [[module-feature-library]], [[module-feature-player]], [[module-feature-playlists]], [[module-feature-search]], [[module-feature-settings]], [[module-feature-tageditor]], [[module-feature-widget]]; concepts
  [[agent-module-ownership]], [[core-model-governance]], [[development-history]], [[knowledge-vault]], [[llm-wiki]], [[multi-module-architecture]], [[offline-privacy-architecture]], [[one-ui-design-system]], [[per-track-artwork]], [[playback-queue-restore]], [[song-not-track]], [[tech-stack]].
- Contradictions: CLAUDE.md "Use Material Design 3 components throughout" vs the kit-only rule
  ([[one-ui-design-system]]); Current Status's "last commit 15821b4" ([[development-history]]). Checked and not
  found: `:core:common` as "Dispatchers, Result types" ([[module-core-common]]).

## [2026-11-09] ingest | docs/agents/Ownership map.md (formerly OWNERSHIP.md)
- Created: [[ownership-map]], [[core-model-governance]]; updated [[agent-module-ownership]] and every module
  entity's `sources:`.
- Contradiction: the map's `:app/.../di/**` rows vs the code (no `di/` in `:app`; DI modules live in
  [[module-core-database]] and [[module-core-datastore]]) — see [[module-app]].

## [2026-11-11] ingest | Custom tags spec, roadmap and phase 1–2 plans
- Sources: `docs/superpowers/specs/2026-11-09-custom-tags-design.md`, `docs/superpowers/plans/2026-11-09-custom-tags-roadmap.md`,
  `docs/superpowers/plans/2026-11-09-custom-tags-phase1-foundation.md`, `docs/superpowers/plans/2026-11-10-custom-tags-phase2-assigning.md`.
- Created: [[custom-tags-spec]], [[custom-tags-roadmap]], [[custom-tags-phase1-plan]], [[custom-tags-phase2-plan]],
  [[custom-tags]], [[module-core-tagio]].
- Updated: [[module-core-database]] (schema v7), [[module-core-data]], [[module-core-model]], [[module-core-ui]],
  [[module-core-designsystem]], [[module-feature-tageditor]], [[module-core-testing]], [[development-history]].
- Contradictions: none new. The spec's "M4A freeform atom" storage is narrowed by the user's 2026-11-10 decision (MP3
  and FLAC writes only); recorded on [[custom-tags]] and [[custom-tags-roadmap]].

## [2026-11-11] lint | before custom tags phase 3
- Structural pass: 43 pages, 0 broken links, 0 orphans, every page has frontmatter.
- Still open from the first ingest: the [[ownership-map]] `:app/.../di/**` rows (see [[module-app]]); CLAUDE.md's
  "Use Material Design 3 components throughout" line vs the kit-only rule ([[one-ui-design-system]]).
- No fixes applied.

## [2026-11-12] ingest | docs/superpowers/plans/2026-11-11-custom-tags-phase3-managing.md
- Created: [[custom-tags-phase3-plan]].
- Updated: [[custom-tags]] (managing section; the phase 2 open question resolved), [[module-feature-tageditor]],
  [[module-core-data]], [[module-core-database]], [[module-core-tagio]], [[module-core-ui]], [[module-app]], index.
- Contradictions: none. The plan's `trackCount` names became `songCount` in code (final review I2,
  [[song-not-track]]); the page uses the code's name.

## [2026-11-12] ingest | docs/superpowers/plans/2026-11-12-custom-tags-phase4-finding.md
- Created: [[custom-tags-phase4-plan]].
- Updated: [[custom-tags]] (finding and showing; all four phases built), [[module-core-data]],
  [[module-core-database]], [[module-core-model]], [[module-core-designsystem]], [[module-core-ui]], [[module-app]],
  [[module-feature-player]], [[module-feature-search]], [[module-feature-library]], index.
- Contradictions: none. The plan put the Now Playing chips "under the title"; they sit under the title and artist (the
  plan's own decision, walked by the user).

## [2026-11-13] ingest | CLAUDE.md
- Re-ingest after the authored vault moved to the numbered layout (`00 Home.md` … `99 Meta/`) and Obsidian's vault
  root moved to the repository root (`.obsidian/` there, `wikiFolder: docs/wiki`).
- Created: none.
- Updated: [[claude-md]] (vault layout, note routing, mentions incl. [[custom-tags]] and [[ownership-map]]),
  [[knowledge-vault]] (rewritten for the new layout and paths), [[llm-wiki]] (plugin location, naming),
  [[development-history]] (new paths, Changelog, all four custom-tags phases), [[ownership-map]] (alias for the moved
  path), index.
- Contradictions: still open — "Use Material Design 3 components throughout" vs the kit-only rule
  ([[one-ui-design-system]]); "last commit `15821b4`" ([[development-history]]). New, minor: the schema scopes name
  uniqueness to "the `docs/` vault" while the vault is now the repo root ([[llm-wiki]]). Older log entries keep the
  paths that were true when written.

## [2026-12-02] ingest | .claude/agents/vault-keeper.md, CLAUDE.md
- New agent `vault-keeper` (2026-12-02); `CLAUDE.md` gained its dispatch lines (Knowledge vault, the ownership quick
  map).
- Created: [[vault-keeper-definition]], [[agent-vault-keeper]].
- Updated: [[claude-md]] (vault-keeper line, mentions), [[knowledge-vault]] (who writes the vault),
  [[agent-module-ownership]] (`docs/` row), index.
- Not touched: [[llm-wiki]] (`reviewed: true`); it could mention that vault-keeper never edits the wiki.
- Contradictions: the `docs/` → vault-keeper row is in `CLAUDE.md` only, not the [[ownership-map]]. Older drift found:
  [[claude-md]] and [[offline-privacy-architecture]] still say fully offline; `CLAUDE.md` says LAN tag sync with
  `:core:sync` since 2026-11-15. A full `CLAUDE.md` re-ingest is due.

## [2026-12-02] ingest | CLAUDE.md
- Full re-ingest: the wiki had missed "privacy first, LAN sync only" (2026-11-15), `:core:sync`, tag sync phases A–D
  and Room v8–v9.
- Correction to the entry above: [[llm-wiki]] is not protected; `reviewed: true` appears only in its body text, not
  its frontmatter. Updated this time.
- Created: [[module-core-sync]].
- Updated: [[claude-md]] (rewritten), [[offline-privacy-architecture]] (rewritten as "Privacy first, LAN sync only";
  slug kept), [[custom-tags]] (sync with the PC), [[multi-module-architecture]] (`:core:sync`, `:core:tagio`),
  [[development-history]] (tag sync), [[llm-wiki]] (vault-keeper), [[module-core-database]] (v9),
  [[module-core-data]] (`TagSyncRepository`), [[module-build-logic]] (the three network checks, checked in
  `app/build.gradle.kts`), [[module-core-permissions]], [[module-app]] (`POST_NOTIFICATIONS`),
  [[module-core-datastore]], [[module-feature-search]], [[module-feature-equalizer]], index.
- Contradictions: the old `checkReleaseManifestNoInternet` no longer exists (code wins:
  `checkReleaseManifestPermissions`). Open: "No Retrofit/OkHttp" vs Coil's OkHttp allowed by the release check (both
  hold); `:core:sync` has no owner agent; "last commit `15821b4`" and "Last Updated 2026-12-01" stale; M3-components
  line vs the kit-only rule.

## [2026-12-05] ingest | .claude/agents/*.md, CLAUDE.md § Agents: who to dispatch when
- The lifecycle agents change (commit `2d94892`): three new agents, code-reviewer rewritten, test-writer narrowed, the
  14 module agents' descriptions, and the five-stage dispatch guide in `CLAUDE.md`.
- Created: [[kotlin-developer-definition]], [[gradle-build-fixer-definition]], [[test-runner-definition]],
  [[code-reviewer-definition]], [[test-writer-definition]], [[module-agent-definitions]] (sources);
  [[agent-kotlin-developer]], [[agent-gradle-build-fixer]], [[agent-test-runner]], [[agent-code-reviewer]],
  [[agent-test-writer]] (entities); [[agent-lifecycle]] (concept).
- Updated: [[claude-md]] (Agents section, quick map), [[agent-module-ownership]] (new owners, two double claims
  resolved), [[agent-vault-keeper]] (stage 5; preload verified), [[module-core-sync]] and [[module-core-common]]
  (owner kotlin-developer), [[module-core-testing]], [[module-app]] (ViewModels to viewmodel-architect, checked in
  the code), [[module-feature-equalizer]] (owner split), index.
- Contradictions: test-writer's body names JUnit 5, Truth and Faker; the catalog has JUnit 4.13.2 and neither (code
  wins). Open, the user's call: `.claude/rules/kotlin-style.md` still bans network use app-wide; the `release-build`,
  `setup-static-analysis` and `setup-modularization` skills carry pre-lifecycle agent lines. Resolved: `:core:sync`
  has an owner; the Ownership map has the vault-keeper row; "Last Updated" is current.

## [2026-12-05] lint | 5 issues, 5 fixed
- Checks 1–4 clean: no broken links, no orphans, index complete, frontmatter complete.
- Fixed: dropped the "Ownership map" alias from [[agent-module-ownership]] (it stays on [[ownership-map]]).
- Fixed: [[agent-lifecycle]] and [[claude-md]] Disagreements — the stale lines in kotlin-style, release-build,
  setup-static-analysis and setup-modularization are resolved by `31aa0d8`; the setup-modularization module graph
  without `:core:sync`/`:core:tagio` stays open.
- Fixed: [[development-history]] — removed the outdated "Last Updated 2026-12-01" bullet; the `15821b4` bullet is
  still true.
- Fixed: [[ownership-map]] refreshed from the 2026-12-05 map (kotlin-developer, `:core:sync`, `:core:tagio`, the
  equalizer split, the lifecycle roles); index line updated.
- Reported, not fixed (later `/wiki-ingest` runs): no concept page for tag sync (14 pages mention it) or the build
  gates; never ingested: README, 10 PHASE docs, 6 of 7 specs, 21 of 26 plans, 6 rules, 24 skills.

## [2026-12-05] ingest | docs/superpowers/plans/2026-11-17-tag-sync-roadmap.md and the phase A–D plans
- Created sources: [[tag-sync-roadmap]], [[tag-sync-phase-a-plan]], [[tag-sync-phase-b-plan]], [[tag-sync-phase-c-plan]],
  [[tag-sync-phase-d-plan]].
- Created concept: [[tag-sync]] (pairing and trust, one sync, file updates, automatic syncs, anti-goals).
- Updated entities: [[module-core-sync]] (contents by phase, dependencies from the build file),
  [[module-core-database]] (v8 tables, phase C queue rules, v9 column), [[module-core-data]] (`TagSyncRepository` by
  phase), [[module-feature-tageditor]] (pairing screen, menu, status line, `SongTagRewriter`, the Apply banner),
  [[module-app]] (`PairWithPc`, `RollaApp` triggers, the release checks).
- Updated concepts: [[offline-privacy-architecture]] (run-time limits), [[custom-tags]], [[development-history]] (body
  line now matches the summary; the phase plans).
- Contradictions: roadmap decision 1 lists `:core:database` and `:core:tagio` as `:core:sync` dependencies, the build
  file has neither (code wins); the roadmap's table names `sync_state` / `sync_file_update` vs `tag_sync_state` /
  `sync_file_updates` in phase B and the code; phase C's "never asks for `POST_NOTIFICATIONS`" overridden by the later
  ADR and `MainActivity`; R11's "each check polls" vs phase D's design call 1 (recorded deviation).

## [2026-12-05] ingest | docs/superpowers/specs/2026-12-05-lifecycle-agents-design.md, docs/superpowers/plans/2026-12-05-lifecycle-agents.md
- Created sources: [[lifecycle-agents-spec]], [[lifecycle-agents-plan]].
- Updated concept: [[agent-lifecycle]] (the recon behind it, the three approaches, non-goals and anti-goals, how it was
  built and what the final review narrowed).
- Updated entities: [[agent-kotlin-developer]], [[agent-gradle-build-fixer]], [[agent-test-runner]],
  [[agent-code-reviewer]], [[agent-test-writer]], [[agent-vault-keeper]] (origin and the new sources).
- Contradictions (spec vs what shipped; the agent files win): kotlin-developer's "`:app` outside navigation";
  "new behaviour needs tests → test-writer"; the module-description form; code-reviewer's Bash; the equaliser split
  added by the final review; test-writer's JUnit 5 / Truth / Faker lines left by Task 2.

## [2026-12-05] ingest | docs/superpowers/specs/2026-10-06-oneui-redesign-design.md, docs/superpowers/specs/2026-10-12-queue-restore-design.md, docs/superpowers/specs/2026-11-08-per-track-artwork-design.md
- Created sources: [[oneui-redesign-spec]], [[queue-restore-spec]], [[per-track-artwork-spec]].
- Rewrote concepts: [[one-ui-design-system]], [[playback-queue-restore]], [[per-track-artwork]]; updated
  [[development-history]].
- Updated entities: [[module-core-designsystem]], [[module-core-ui]], [[module-app]], [[module-feature-library]],
  [[module-feature-player]], [[module-core-media]], [[module-core-database]], [[module-core-data]],
  [[module-core-model]], [[module-core-common]], [[module-feature-widget]], [[module-feature-tageditor]],
  [[module-feature-equalizer]], [[module-feature-settings]], [[module-feature-search]], [[module-feature-playlists]].
- Contradictions (code wins): queue restore's `MediaLibraryService` non-goal and Media3 1.4.1 / Room 2.6.1 (now a
  `MediaLibraryService`, 1.11.1, 2.8.5); the redesign's album, artist and folder artwork (removed by per-track
  artwork); the queue sheet as `ModalBottomSheet` and `TextButton("Save as preset")` (kit components in code); the
  no-INTERNET release check (now `checkReleaseManifestPermissions`); per-track artwork's open migration choice
  (derived at read time).
- Not ingested: `docs/superpowers/specs/2026-10-15-panel-resume-design.md`, which the queue restore pages point to.

## [2026-12-05] ingest | docs/superpowers/specs/2026-10-15-panel-resume-design.md
- Created source: [[panel-resume-spec]].
- Updated concepts: [[playback-queue-restore]] (the System UI card; its open note resolved), [[per-track-artwork]]
  (why the resume card shows the white note), [[offline-privacy-architecture]] (what other apps can read through the
  recent root), [[development-history]].
- Updated entity [[module-core-media]] and source [[queue-restore-spec]] (link to the new page).
- Contradictions: §6's album-art URI for the card vs the code's white-note bytes (P12/P14, user decision; code wins);
  §3's "Room stays at version 5" (v9 today). Open: no stock-Android verification; the Samsung spike has no recorded
  outcome.
- Not ingested: the Media3 1.11 upgrade spec and the panel-resume plan, linked by path.

## [2026-12-05] lint | vault links: 44 pages linked to the authored vault
- The user approved making the wiki the vault's entry point (`CLAUDE.md` "Vault first, entered through the wiki";
  [[LLM wiki beside the vault]]). Before this pass no wiki page linked a vault note and no vault note linked the wiki.
- Every entity and concept page (29 entities, 15 concepts) now ends `## Related` with a `Vault:` line naming the
  authored module, feature, agent, decision and knowledge notes it summarises; `updated:` set to 2026-12-05.
- Every active decision and feature note, and every knowledge note, is reached by at least one `Vault:` line.
  Superseded notes are not linked.
- The schema (`CLAUDE.md` "Page format"), `/wiki-ingest` step 5, `/wiki-query` step 1 and the new `/wiki-lint`
  check 10 keep the line current. No claims changed; lint checks 1–4 and the alias check are clean.
