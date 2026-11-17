---
type: module
status: active
gradle: "build-logic/"
code: "build-logic"
owners: ["[[build-tooling-agent]]"]
tags: [module]
related: ["[[Modules]]", "[[Multi-module architecture]]", "[[Release build fails on INTERNET permission]]"]
---

# build-logic

`build-logic/` — Convention plugins (included build), the version catalog (`gradle/libs.versions.toml`), detekt/Spotless/lint config, `checkReleaseManifestPermissions` (replaced `checkReleaseManifestNoInternet` 2026-11-17), the release dependency check, `checkNoMaterialIcons`.

- **Owner agent(s):** [[build-tooling-agent]]
- **Features:** —
- **Decisions and rules:** [[Multi-module architecture]], [[Release build fails on INTERNET permission]]
