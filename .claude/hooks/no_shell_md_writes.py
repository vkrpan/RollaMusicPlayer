"""PreToolUse hook: refuse shell commands that write Markdown content.

Rule docs/07 Development/Rules/Edit files with Write and Edit, not the shell.md: vault notes, ledgers, briefs and
observation files are edited with the Edit and Write tools, never with `sed -i`, heredocs, echo/printf redirects or
PowerShell's Set-Content/Add-Content/Out-File. Broken three times by the controller (2026-11-17, 11-26, 11-30), the
last time while the harness's auto-mode advice said shell edits were fine, so wording alone did not hold.

Allowed on purpose: `cat <file written with Write> >> ledger.md` (superpowers-extras SDD §5), a Python script run
with `python -I` (the rule's bulk-change route), `mv`/`cp`, and git commands (commit messages mention .md files).

`python no_shell_md_writes.py --selftest` runs the self-check. Exit 2 blocks the call and shows stderr to Claude.
shortcut: regex speed bump, not a parser; a write it cannot see (a script file) passes. Upgrade only if one slips by.
"""
import json
import re
import sys

MD = r"""("[^"]*\.md"|'[^']*\.md'|[^\s"'|;&<>()]+\.md)(?![\w.])"""
REDIRECT_TO_MD = re.compile(r"(?<![0-9&])>{1,2}\s*" + MD)
TEE_TO_MD = re.compile(r"\btee\b[^|;&]*\.md\b")
INLINE_SOURCE = re.compile(r"<<|\becho\b|\bprintf\b")
SED_IN_PLACE = re.compile(r"\b(sed\s+(-[a-zA-Z]*i|--in-place)|perl\s+-\w*i)")
PS_WRITE = re.compile(r"\b(Set-Content|Add-Content|Out-File)\b", re.IGNORECASE)
HAS_MD = re.compile(r"\.md\b")
GIT = re.compile(r"(^|[;&|]\s*)git\s")

MESSAGE = (
    "Blocked by the project hook .claude/hooks/no_shell_md_writes.py: this shell command writes a .md file. "
    "Use the Edit tool for a change in place, or Write for a new file "
    "(rule docs/07 Development/Rules/Edit files with Write and Edit, not the shell.md). "
    "Appending a file you wrote with Write (cat scratch.md >> ledger.md) is allowed."
)


def writes_markdown(command):
    if not HAS_MD.search(command) or GIT.search(command):
        return False
    if SED_IN_PLACE.search(command) or PS_WRITE.search(command):
        return True
    if INLINE_SOURCE.search(command):
        return bool(REDIRECT_TO_MD.search(command) or TEE_TO_MD.search(command))
    return False


def selftest():
    blocked = [
        'sed -i "s/to-distill/distilled/" "docs/08 Project/History/sessions/a b.md"',
        "sed -i.bak 's/a/b/' notes.md",
        "cat >> \"docs/08 Project/x.md\" <<'EOF'\nline\nEOF",
        "echo hi > README.md",
        "printf '%s\\n' x >> ledger.md",
        "cat <<EOF | tee -a progress.md\nx\nEOF",
        "Set-Content -Path 'docs\\x.md' -Value 'a'",
        "'a' | Out-File notes.md",
        "perl -pi -e 's/a/b/' x.md",
    ]
    allowed = [
        "cat /tmp/scratch.md >> progress.md",
        "git commit -m \"$(cat <<'EOF'\ndocs: x -> y.md\nEOF\n)\"",
        "grep -n status docs/x.md > /tmp/out.txt",
        "python -I fix.py docs/x.md",
        'mv "obs/0025-a.md" "obs/archive/"',
        "sed -n 1,20p docs/x.md",
        "echo done 2>&1",
        "./gradlew build > build.log",
        "cat docs/x.md",
    ]
    for c in blocked:
        assert writes_markdown(c), "should block: " + c
    for c in allowed:
        assert not writes_markdown(c), "should allow: " + c
    print("selftest ok: %d blocked, %d allowed" % (len(blocked), len(allowed)))


def main():
    if sys.argv[1:] == ["--selftest"]:
        selftest()
        return 0
    try:
        payload = json.loads(sys.stdin.buffer.read().decode("utf-8", errors="replace") or "{}")
    except ValueError:
        return 0  # never break the session on a malformed payload
    command = (payload.get("tool_input") or {}).get("command") or ""
    if writes_markdown(command):
        print(MESSAGE, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
