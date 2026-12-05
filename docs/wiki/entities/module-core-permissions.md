---
type: entity
summary: "The runtime media permission gate and flow (storage only)."
aliases: [":core:permissions"]
tags: [module]
sources: ["[[sources/claude-md]]", "[[sources/ownership-map]]"]
updated: 2026-12-05
---
# :core:permissions

The runtime media permission gate and flow (storage only).

The version-aware media permission (`READ_MEDIA_AUDIO` on 13+, `READ_EXTERNAL_STORAGE` before), rationale UI and the
Compose permission gate. The gate is storage only. The app's other permissions are outside it
([[offline-privacy-architecture]]): `INTERNET` and `ACCESS_NETWORK_STATE` are install-time (LAN tag sync,
[[module-core-sync]]), and `POST_NOTIFICATIONS` (13+) is asked once after a pairing in [[module-app]].

- **Owner:** permissions-agent ([[agent-module-ownership]]).

## Related
[[claude-md]], [[ownership-map]], [[offline-privacy-architecture]], [[agent-module-ownership]], [[module-core-sync]], [[module-app]]
Vault: [[core-permissions]], [[Permissions]], [[The app asks for notification permission after pairing]]
