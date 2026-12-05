---
type: source
summary: "The lifecycle agents implementation plan: three new agents, the code-reviewer rewrite and test-writer trim, new module-agent descriptions, CLAUDE.md's dispatch section, vault-keeper's first run and smoke dispatches."
aliases: ["2026-12-05-lifecycle-agents", "lifecycle agents plan"]
tags: [source, agents, plan]
sources: []
updated: 2026-12-05
---
# Lifecycle agents — implementation plan

The lifecycle agents implementation plan: three new agents, the code-reviewer rewrite and test-writer trim, new
module-agent descriptions, CLAUDE.md's dispatch section, vault-keeper's first run and smoke dispatches.

Raw source: `docs/superpowers/plans/2026-12-05-lifecycle-agents.md`, implementing [[lifecycle-agents-spec]]; executed
inline by the main session (the user chose "native"), then a fresh whole-change review; committed as `2d94892`.

**Global constraints:** every agent on Opus; a one- or two-sentence description leading with the work, containing
"Use proactively" and the trigger; body order Read first → Steps → Rules → Done when → Report, the report ending in
the cross-system impact; agents never commit or push; any `adb` under the Device safety rule on the Motorola; `.md`
files written with Write and Edit only; no agent text may call `INTERNET` or `HttpsURLConnection` a violation by itself
([[offline-privacy-architecture]]).

**Review focus:** two descriptions matching one request (test-writer and test-runner); a new agent not dispatchable
until a session restart; a Gradle run outliving the 120 s default (every build and test command carries the 600 s
timeout); a module agent still banning `INTERNET` outright; `CLAUDE.md`'s quick map and the new section disagreeing on
an owner.

**Tasks:**
1. Write [[agent-kotlin-developer]], [[agent-gradle-build-fixer]] (classifies Spotless, detekt, the network gates, a
   locked `classes.jar`, KSP/Room, dependency resolution; a privacy gate that fires is a breach, never a widened
   allowlist) and [[agent-test-runner]]; verify the frontmatter with a YAML parse (three names, Opus, descriptions
   under 400 characters).
2. Rewrite [[agent-code-reviewer]] (tools `Read, Grep, Glob, Bash`, Bash only for `git`: a recorded deviation from
   "read-only"; severity Critical / Important / Minor, a binding-rule breach at least Important) and trim
   [[agent-test-writer]]; grep both for any outright network ban.
3. Rewrite the module agents' descriptions, add Write to every editing agent (compose-performance-auditor stays
   read-only), rewrite outright network bans to "no network code outside `:core:sync`"; verify 20 names, every
   description with "Use proactively" ([[module-agent-definitions]]).
4. Add `CLAUDE.md` § "Agents: who to dispatch when" before the quick map, give `:core:sync` and unowned modules to
   kotlin-developer, and audit `.claude/skills`, `.claude/rules` and `.claude/commands` for stale agent lines (skills
   listed for the user, not edited) ([[claude-md]], [[agent-module-ownership]]).
5. Dispatch [[agent-vault-keeper]] for its first real run with the changed files and the entity list, then check its
   work against `git diff --stat docs` and record whether its `skills:` preload loaded.
6. Smoke dispatches: test-runner on `:core:sync`; four sample requests mapped to exactly one agent each; code-reviewer
   on the uncommitted change (it must not flag `:core:sync` network code); gradle-build-fixer on a green build.

## Mentions
[[agent-lifecycle]], [[agent-kotlin-developer]], [[agent-gradle-build-fixer]], [[agent-test-runner]],
[[agent-code-reviewer]], [[agent-test-writer]], [[agent-vault-keeper]], [[module-agent-definitions]],
[[agent-module-ownership]], [[module-core-sync]], [[offline-privacy-architecture]], [[claude-md]], [[knowledge-vault]]

## Related
[[lifecycle-agents-spec]], [[agent-lifecycle]]

## Disagreements & open questions
- Task 2 corrects only test-writer's lines that contradict the LAN sync rule; its "Testing Frameworks" list still names
  JUnit 5, Truth and Faker, which the version catalog does not have ([[agent-test-writer]], [[test-writer-definition]]).
- Task 1's kotlin-developer brief (":app outside navigation") and Task 3's description form were narrowed by the final
  review; see [[lifecycle-agents-spec]].
