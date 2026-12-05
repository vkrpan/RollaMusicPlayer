---
type: entity
summary: "Shared non-model utilities; today only the Unicode-aware library order."
aliases: [":core:common"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]", "[[sources/kotlin-developer-definition]]", "[[sources/oneui-redesign-spec]]"]
updated: 2026-12-05
---
# :core:common

Shared non-model utilities; today only the Unicode-aware library order.

Holds the library order (`text/LibraryOrder.kt`: `indexLetter`, `sortedByLibraryName`), shared by [[module-core-data]] and
[[module-core-designsystem]]. Dispatcher qualifiers are still per module (`CoreDataIoDispatcher`, `TagEditorIoDispatcher`,
`WidgetIoDispatcher`).

- **The order** ([[oneui-redesign-spec]] §9.0): the section first (`indexLetter`: the first character after leading
  whitespace, accents stripped, uppercased; `A`–`Z` or `#`, with `#` first), then a ROOT `Collator` at PRIMARY
  strength, then a tie-break per list. So each A–Z rail section is one contiguous run. Names in `#` (digits,
  non-Latin scripts, "Ø") come before A; locale alphabets are not followed.
- **Owner:** [[agent-kotlin-developer]] since 2026-12-05; before that code-reviewer, as light governance
  ([[agent-module-ownership]]).

## Related
[[claude-md]], [[ownership-map]], [[module-core-data]], [[module-core-designsystem]], [[agent-module-ownership]],
[[agent-kotlin-developer]], [[oneui-redesign-spec]]
Vault: [[core-common]], [[One library order]]

## Disagreements & open questions
- An older `CLAUDE.md` described this module as holding "Dispatchers, Result types". The current
  [[claude-md]] says the library order, and the code agrees: `core/common/.../text/LibraryOrder.kt` is its only
  source file. Resolved; no drift today.
- Open: moving the per-module dispatcher qualifiers here is a backlog idea, not done.
