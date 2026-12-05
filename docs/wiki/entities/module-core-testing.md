---
type: entity
summary: "Shared test fakes, fixtures and rules."
aliases: [":core:testing"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/custom-tags-phase1-plan]]", "[[sources/test-writer-definition]]"]
updated: 2026-12-05
---
# :core:testing

Shared test fakes, fixtures and rules.

Fakes, fixtures and test rules shared by the other modules' tests.

- **Owner:** [[agent-test-writer]] ([[agent-module-ownership]]). Implementing agents also use its fakes when they
  write their own tests first ([[agent-lifecycle]]).
- Audio fixtures (`core.testing.audio`: MP3, ID3v1-only MP3, FLAC, M4A with freeform atoms) and `FakeCustomTagDao`
  ([[custom-tags]], [[module-core-tagio]]).

## Related
[[claude-md]], [[ownership-map]], [[agent-module-ownership]], [[agent-test-writer]], [[agent-lifecycle]]
Vault: [[core-testing]], [[Testing]], [[Robolectric screens and pixel tests]], [[Robolectric looper, dialogs and debounce]]
