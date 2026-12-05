---
type: entity
summary: "Subagent that implements Kotlin spanning modules or sitting in :core:sync or :core:common, test first, smallest diff."
aliases: ["kotlin-developer"]
tags: [agent]
sources: ["[[sources/kotlin-developer-definition]]", "[[sources/claude-md]]", "[[sources/lifecycle-agents-spec]]", "[[sources/lifecycle-agents-plan]]"]
updated: 2026-12-05
---
# kotlin-developer (agent)

Subagent that implements Kotlin spanning modules or sitting in :core:sync or :core:common, test first, smallest diff.

Defined in `.claude/agents/kotlin-developer.md` ([[kotlin-developer-definition]]); added 2026-12-05 as stage 1 of the
[[agent-lifecycle]] for work no module agent owns ([[lifecycle-agents-spec]], [[lifecycle-agents-plan]] Task 1).

**When it runs:** a plan task, spec section or bug whose change spans modules, or sits in [[module-core-sync]] or
[[module-core-common]] (it is their owner in [[agent-module-ownership]]). A change inside one owned module, or one
owned file of [[module-app]], goes to that owner instead.

**What it does:** reads the brief, the binding `.claude/rules` files and the vault notes for the area; finds callers
before changing a signature; writes the failing test first; keeps the module graph ([[multi-module-architecture]]),
network code in [[module-core-sync]] only ([[offline-privacy-architecture]]) and the design tokens
([[one-ui-design-system]]).

**Done when:** each touched module's tests pass and `spotlessCheck detekt checkNoNetwork` exits 0, with the result
lines quoted. Failures it cannot fix go to [[agent-gradle-build-fixer]] or [[agent-test-runner]].

**Report:** files changed, RED then GREEN lines, result lines, vault entities for [[agent-vault-keeper]], and
`Cross-system impact`.

## Related
[[kotlin-developer-definition]], [[agent-lifecycle]], [[agent-module-ownership]], [[module-core-sync]],
[[module-core-common]], [[claude-md]], [[lifecycle-agents-spec]]
Vault: [[kotlin-developer]], [[Agents]], [[Lifecycle agents beside module owners]], [[Ownership map]], [[Edit replace_all matches deeper indentation]], [[Shell heredocs fail on large files]], [[Unicode escapes can vanish when an agent writes a file]]

## Disagreements & open questions
- The spec also gave it "`:app` outside navigation"; the final review narrowed that, so an `:app` file goes to its
  Ownership map row and only a file no row names falls here ([[agent-module-ownership]]). The agent file wins.
