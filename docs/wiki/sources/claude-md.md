---
type: source
summary: "The project memory file every agent loads: start-up protocol, the vault and wiki rules, the product, architecture, stack, modules, agents and status."
aliases: ["CLAUDE.md"]
tags: [source]
sources: []
updated: 2026-12-05
---
# Source: CLAUDE.md

The project memory file every agent loads: start-up protocol, the vault and wiki rules, the product, architecture, stack, modules, agents and status.

**What it covers:** the instruction file every Claude Code session in this repository loads (re-ingested in full
2026-12-02). It sets the start-up protocol (the task-observer skill and its Session Start Protocol before the first
tool call, skill selection by the decision at hand, the observation-log checks); describes the authored
[[knowledge-vault]], where each kind of note goes and who writes it; defines this wiki's schema ([[llm-wiki]]); and
describes the product, the privacy architecture, the stack, the features, the module tree, the agent-to-module quick
map, key design decisions and the current status.

**Key decisions it records:**
- **Privacy first, LAN sync only** (since 2026-11-15, replacing "fully offline"): the only network traffic is
  [[custom-tags]] list sync with the paired PC over pinned HTTPS; all network code in [[module-core-sync]], enforced by
  `checkNoNetwork`, `checkReleaseManifestPermissions` and `checkReleaseNetworkLibraries`
  ([[offline-privacy-architecture]], [[module-build-logic]]).
- Permissions: `READ_MEDIA_AUDIO` or `READ_EXTERNAL_STORAGE`; `INTERNET` and `ACCESS_NETWORK_STATE` for LAN tag sync
  only; `POST_NOTIFICATIONS` for tag sync's notification ([[module-core-permissions]], [[module-app]]).
- Multi-module, feature + core, with a strict dependency direction ([[multi-module-architecture]]).
- Media3 over MediaPlayer, Compose, MVVM, Room, Hilt, a foreground service ([[tech-stack]]).
- The One UI–inspired dark design system built from tokens and a kit ([[one-ui-design-system]]).
- `Song` in code, "Tracks" on screen ([[song-not-track]]).
- The persistent playback queue ([[playback-queue-restore]]), per-track artwork ([[per-track-artwork]]) and custom
  tags stored in each file's `ROLLA_TAGS` field, synced with the PC ([[custom-tags]]). Room is at v9
  ([[module-core-database]]).
- The authored vault uses a numbered layout (`00 Home.md` … `99 Meta/`) and Obsidian opens the whole repository as the
  vault ([[knowledge-vault]]). Every change reaches every vault note it touches; subagents report the entities, and
  the controller writes the vault, itself or through [[agent-vault-keeper]] (since 2026-12-02). Compaction summaries
  are saved by a hook and distilled.
- **Agents: who to dispatch when** (since 2026-12-05): every change passes five stages, each with a named agent:
  write (the module owner or [[agent-kotlin-developer]]), a failing build ([[agent-gradle-build-fixer]]), tests
  ([[agent-test-writer]] for test-only tasks and untested behaviour, [[agent-test-runner]] after every change), review
  ([[agent-code-reviewer]] before every commit or merge) and the vault ([[agent-vault-keeper]]). Agents report and
  never commit; plan executions dispatch them, not `general-purpose` ([[agent-lifecycle]]).
- The quick map under that section gives each module an owner agent: `:core:sync` and `:core:common` to
  kotlin-developer, `:app` ViewModels to viewmodel-architect, `:feature:equalizer` state and logic to equalizer-agent
  (layout-only changes to ui-builder), `docs/` (not `docs/wiki/`) to vault-keeper ([[agent-module-ownership]],
  [[module-agent-definitions]]).
- History: v1.0, the One UI redesign, per-track artwork, custom tags, and tag sync phases A–D on `feat/tag-sync`
  ([[development-history]]).

## Mentions
[[module-app]], [[module-core-model]], [[module-core-common]], [[module-core-database]], [[module-core-datastore]],
[[module-core-data]], [[module-core-media]], [[module-core-designsystem]], [[module-core-ui]],
[[module-core-tagio]], [[module-core-sync]], [[module-core-permissions]], [[module-core-testing]],
[[module-feature-library]], [[module-feature-search]], [[module-feature-player]], [[module-feature-equalizer]],
[[module-feature-playlists]], [[module-feature-tageditor]], [[module-feature-settings]], [[module-feature-widget]],
[[module-baselineprofile]], [[module-build-logic]], [[offline-privacy-architecture]], [[multi-module-architecture]],
[[agent-module-ownership]], [[agent-vault-keeper]], [[agent-lifecycle]], [[agent-kotlin-developer]],
[[agent-gradle-build-fixer]], [[agent-test-writer]], [[agent-test-runner]], [[agent-code-reviewer]],
[[module-agent-definitions]], [[song-not-track]], [[per-track-artwork]],
[[playback-queue-restore]], [[custom-tags]], [[one-ui-design-system]], [[tech-stack]], [[development-history]],
[[knowledge-vault]], [[llm-wiki]], [[ownership-map]]

## Related
[[knowledge-vault]], [[llm-wiki]], [[offline-privacy-architecture]], [[module-core-sync]],
[[multi-module-architecture]], [[tech-stack]], [[one-ui-design-system]], [[song-not-track]],
[[playback-queue-restore]], [[per-track-artwork]], [[custom-tags]], [[agent-module-ownership]],
[[agent-vault-keeper]], [[agent-lifecycle]], [[ownership-map]], [[development-history]]

## Disagreements & open questions
- The Notes line "Use Material Design 3 components throughout" conflicts with the kit-only rule
  ([[one-ui-design-system]]).
- Current Status still names `15821b4` as the redesign's last commit while the branch has moved on
  ([[development-history]]). (The "Last Updated" line is current again: 2026-12-05, the lifecycle agents.)
- § Technical Implications says "No Retrofit/OkHttp" while `checkReleaseNetworkLibraries` allows Coil's OkHttp as a
  transitive library. Both hold: no HTTP client does networking, and Coil refuses `http`/`https`
  ([[offline-privacy-architecture]]).
- Resolved 2026-12-05: the quick map now gives `:core:sync` an owner, [[agent-kotlin-developer]] ([[module-core-sync]]).
- Resolved 2026-12-05: `.claude/rules/kotlin-style.md`, which this file binds, no longer bans network use app-wide;
  its checklist allows network code in `:core:sync` only, under the release allowlists ([[agent-lifecycle]],
  [[offline-privacy-architecture]]).
- The wiki schema says page names must be unique "across the whole `docs/` vault", but the vault is the repository
  root, so `CLAUDE.md`, `README.md` and other repo Markdown share the namespace. No clash today ([[llm-wiki]]).
- `:core:common` holds the library order; the text and the code agree ([[module-core-common]]).
