---
type: source
summary: "The 14 module agent definitions in .claude/agents/: one owner per module or concern, each with a 'Use proactively' trigger and a precedence note."
aliases: [".claude/agents (module agents)", "module agents"]
tags: [source, agents]
sources: []
updated: 2026-12-05
---
# Source: the module agent definitions (.claude/agents/*.md)

The 14 module agent definitions in .claude/agents/: one owner per module or concern, each with a 'Use proactively' trigger and a precedence note.

**What it covers:** audio-engineer, build-tooling-agent, compose-animation-agent, compose-performance-auditor,
data-layer-agent, equalizer-agent, m3-design-system-agent, media-scanning-agent, navigation-agent, permissions-agent,
tag-editor-agent, ui-builder, viewmodel-architect and widget-agent. The lifecycle agents have their own pages
([[kotlin-developer-definition]], [[gradle-build-fixer-definition]], [[test-runner-definition]],
[[code-reviewer-definition]], [[test-writer-definition]], [[vault-keeper-definition]]).

**Key decisions it records (2026-12-05 pass):**
- Each description names the module and says when to use it ("Implements X in Y … Use proactively when …"):

  | Agent | Owns |
  |---|---|
  | audio-engineer | playback in [[module-core-media]]; the equalizer effect is equalizer-agent's |
  | build-tooling-agent | intended build changes: build files, version catalog, [[module-build-logic]], R8, [[module-baselineprofile]], detekt/Spotless config, the network gates |
  | compose-animation-agent | motion on any screen |
  | compose-performance-auditor | recomposition and jank audits; read-only (Read, Grep, Glob) |
  | data-layer-agent | Room in [[module-core-database]], [[module-core-datastore]], the repositories in [[module-core-data]] |
  | equalizer-agent | the effect, band mapping, gains, presets and [[module-feature-equalizer]] state and logic; layout-only Equaliser changes go to ui-builder |
  | m3-design-system-agent | [[module-core-designsystem]]: tokens, `RollaIcons`, the kit, `ContrastTest` |
  | media-scanning-agent | the scan in [[module-core-data]] `scanner/` |
  | navigation-agent | the graph in [[module-app]] |
  | permissions-agent | the media-permission gate in [[module-core-permissions]] |
  | tag-editor-agent | [[module-core-tagio]] and [[module-feature-tageditor]] |
  | ui-builder | screens, sheets, dialogs and rows in [[module-core-ui]] and `:feature:*`, layout-only Equaliser changes included |
  | viewmodel-architect | ViewModels and UI state in `:feature:*` and [[module-app]], except the equalizer's |
  | widget-agent | [[module-feature-widget]] |

- Every editing agent has the Write tool; compose-performance-auditor stays read-only.
- A precedence note under each frontmatter: `CLAUDE.md`, `.claude/rules/` and the vault rules win over the body, which
  predates the multi-module layout and the LAN sync rule. Before reporting done the agent runs its modules' tests and
  `spotlessCheck detekt checkNoNetwork` (600000 ms timeout), lists the vault entities it touched, ends with
  `Cross-system impact` and never commits.
- App-wide offline and network bans in the bodies were scoped to the module, with tag sync's exception
  ([[offline-privacy-architecture]]). permissions-agent keeps the `WRITE_EXTERNAL_STORAGE` (maxSdk 28) declaration that
  tag writes need on API 24–28; it belongs to tag-editor-agent.

## Mentions
[[agent-module-ownership]], [[agent-lifecycle]], [[module-core-media]], [[module-build-logic]],
[[module-baselineprofile]], [[module-core-database]], [[module-core-datastore]], [[module-core-data]],
[[module-feature-equalizer]], [[module-core-designsystem]], [[module-app]], [[module-core-permissions]],
[[module-core-tagio]], [[module-feature-tageditor]], [[module-core-ui]], [[module-feature-widget]],
[[offline-privacy-architecture]], [[kotlin-developer-definition]], [[gradle-build-fixer-definition]],
[[test-runner-definition]], [[code-reviewer-definition]], [[test-writer-definition]], [[vault-keeper-definition]]

## Related
[[agent-module-ownership]], [[agent-lifecycle]], [[ownership-map]], [[claude-md]]

## Disagreements & open questions
- The bodies below the precedence notes are long and partly stale (old single-module paths, generic advice); slimming
  them is open work in the vault Backlog. The note makes the binding sources win meanwhile.
