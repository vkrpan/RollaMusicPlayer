---
type: decision
adr: "ADR-029"
status: active
date: 2026-11-26
source: "user, 2026-11-26: \"add POST_NOTIFICATIONS\" (after tag sync phase C showed the notification never posts on Android 13+)"
tags: [privacy, permissions, notifications, sync]
related: ["[[Decisions]]", "[[Network is allowed for LAN tag sync only]]", "[[Privacy first, LAN sync only]]", "[[core-sync]]", "[[Custom tags]]"]
---

# The app asks for notification permission after pairing

**Decision:** Rolla declares `POST_NOTIFICATIONS` (in `:core:sync`'s manifest, on the release allowlist in
`app/build.gradle.kts`) and, on Android 13+, asks for it once a pairing with the PC succeeds: the "Paired with your PC"
line handed back to Manage tags launches the system request (`PairingHandBack` in `MainActivity.kt`). It replaces the
part of [[Network is allowed for LAN tag sync only]] that said the notification shows "only if notification permission
is already granted".

**Why:** tag sync phase C's "Update N tracks for synced tag changes" notification never showed on the owner's phone
(Android 16): the app neither declared nor asked for the permission. Phase D adds automatic syncs, which mostly run
while Manage tags is closed, so the notification is how the owner learns that files wait for Apply.

**How it behaves:**
- Asked only at the pairing moment, when the user has just chosen sync. The system shows nothing when the permission is
  already granted or denied for good. A new pairing asks again.
- A denial is fine: `TagSyncNotifier` checks the permission before every post, and the banner on Manage tags still
  shows the pending updates.
- Below Android 13 nothing is asked (notifications are allowed by default).

**Consequences:**
- The release manifest now carries 10 permissions; `checkReleaseManifestPermissions` passes with
  `POST_NOTIFICATIONS` on the list.
- The media permission gate (`permissions-agent`, `handle-runtime-permissions`) stays storage-only; this is the one
  other runtime permission.
- Not device-verified yet: the ask shows on the next pairing (Unpair and pair again).
