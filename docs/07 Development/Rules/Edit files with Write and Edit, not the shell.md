---
type: rule
status: active
date: 2026-10-07
source: "user rule after sed -i stripped CRLF (2026-10-07); heredoc failures 2026-07-08/09 and 2026-10-09"
tags: [tooling, workflow]
related: ["[[Rules]]", "[[Spotless and line endings]]", "[[Shell heredocs fail on large files]]"]
---

# Edit files with Write and Edit, not the shell

**Rule:**
- Never `sed -i` a source file.
- Never write Kotlin, Gradle or XML through a shell heredoc.
- Briefs, ledgers and reports are written with the Write/Edit tools too.
- So are vault notes and every other `.md` file, including one-line edits: a frontmatter `status:` flip, an appended
  section, a batch of the same change across several notes.
- This rule wins over the harness's general advice that shell edits are fine when simpler.

**Why:** `sed -i` in Git Bash turns the checkout's CRLF files to LF, and Spotless then fails on every line
([[Spotless and line endings]]). Large or quote-heavy heredocs fail with spurious errors
([[Shell heredocs fail on large files]]).

**How to apply:** use Edit for in-place changes and Write for new files. A bulk mechanical change can be a Python script
that reads bytes, replaces, and writes bytes back (line endings preserved), run with `python -I`. Tell subagents the
same rule in their brief.
- **Several notes, same change:** one Edit call per note, sent in one batch. Not a `sed` loop.
- **Appending a section:** Edit with the file's last line as `old_string`. A ledger append may go through a scratch
  file written with Write, then `cat scratch >> ledger.md`.

**Enforced by a hook (2026-12-01):** the rule was broken three times (2026-11-17, 2026-11-26, 2026-11-30), the last
time on a session note while following the harness's advice. The PreToolUse hook `.claude/hooks/no_shell_md_writes.py`
(registered in `.claude/settings.local.json`, matcher `Bash|PowerShell`) refuses a command that writes a `.md` file
through `sed -i`, `perl -pi`, a heredoc, `echo` or `printf` redirected or piped to `tee`, or PowerShell's
`Set-Content`, `Add-Content` or `Out-File`. Git commands, `mv`/`cp`, `cat file >> x.md` and Python scripts pass.
`python -I .claude/hooks/no_shell_md_writes.py --selftest` checks it. It is a regex speed bump, not a parser: it does
not cover source files, and a write it cannot see (a script file) passes. One `sed -i` on a session note still got
through on 2026-12-02 (command form not recorded); every `sed -i` form probed on 2026-12-05 (quoted path with spaces,
`cd` first, `-e`, `-i.bak`) is blocked, so the likely gap is a path the command does not spell out, such as a
variable or a glob. It also false-positives: on 2026-12-05 it refused a read-only `grep` whose pattern held the
text "sed -i" next to a `.md` path, and a heredoc append to a git-ignored ledger. Search with Grep and change the
file with Read and Edit instead.
