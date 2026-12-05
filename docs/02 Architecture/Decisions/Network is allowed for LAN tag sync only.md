---
type: decision
adr: "ADR-028"
status: active
date: 2026-11-15
source: "user, 2026-11-15, NTK tag sync design (hub: `docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md`, NTK-ADR-005 and NTK-ADR-006)"
tags: [privacy, network, custom-tags, sync]
related: ["[[Decisions]]", "[[Privacy first, LAN sync only]]", "[[Offline and privacy first]]", "[[Custom tags]]", "[[Release build fails on INTERNET permission]]", "[[Tag list file]]"]
---

# Network is allowed for LAN tag sync only

**Decision:** Rolla may hold `INTERNET` and sync its custom tag and subtag lists with YouTubePlaylistService (YPS) on the user's PC. YPS holds the master list for the whole NTK solution (Rolla, AudioFileExplorer, YPS). Nothing else goes over the network. The offline rule is replaced by [[Privacy first, LAN sync only]].

**How it will work** (sync phase; not built). Details are in the hub design, § 5 and § 6:
- **Pairing:** Manage tags ⋮ → "Pair with PC". The phone finds YPS by UDP broadcast or a typed address, the user types the 6-digit code that AudioFileExplorer shows, and the phone pins the PC's certificate fingerprint. No camera.
- **Sync:**
  - "Sync with PC" sits in Manage tags ⋮.
  - Automatic triggers: app start and resume, after a local tag change (debounced), and every 15 minutes via WorkManager on unmetered Wi-Fi. A cheap revision poll comes first.
  - **Automatic syncs run on Wi-Fi only** (user, 2026-11-26, phase D brainstorming): off Wi-Fi (mobile data, a foreign network) no automatic trigger reaches out, so no discovery broadcast goes onto a network that is not home. "Sync with PC" by hand works on any network.
  - The result is applied silently through the existing import path, without the clash dialog (the PC's merge already resolved clashes), followed by `reserveIds`. Manage tags shows a "Last synced …" line.
- **Merge rule:** the phone keeps its IDs. The PC renumbers its own entries and rewrites PC files.
- **File updates** the PC asks for (an ID remap, or an ID strip after a PC-side delete) are stored in Room. They wait for the user's write consent: "Update N tracks · Apply" banner, plus a notification only if notification permission is already granted (since 2026-11-26 the app asks for it after a pairing: [[The app asks for notification permission after pairing]]).

**Why:** the user wants tags created in AFE or YPS to appear on the phone without copying list files by hand. YPS runs all the time on the PC.

**Consequences:**
- [[Tag list file]] export and import stay available as a manual fallback.
- [[Release build fails on INTERNET permission]] is replaced in the sync phase.
- The build, `code-reviewer` and `permissions-agent` instructions (`.claude/`) must be updated in that phase before they block it. The build checks were updated with tag sync ([[core-sync]] § Build checks); the agent definitions on 2026-12-05 ([[Lifecycle agents beside module owners]]: network code only in `:core:sync`).
