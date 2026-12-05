# RollaMusicPlayer - Project Memory

Before the first tool call of any session — and before writing or
proposing a plan, not merely before executing one — invoke the
task-observer skill AND execute its Session Start Protocol (storage
check, frontmatter scan, review trigger). Loading the skill and running
the protocol are separate steps; a session that loads the file and stops
has activated nothing. Any turn that will involve a tool call counts; do
not classify the session as "too simple" from its opening message.

Select skills on the DECISION the request is about, not on the artefact it
arrived as. Name what the user is deciding, then match the installed skill
descriptions against that — a request handed over as a file to review
still needs the skill whose description names its subject.

After completing each task, list the observation records written this
session in the same turn and report a one-line summary from that listing
(ids and titles, or "none logged and why") — never from memory of
writing them. This is the activation backstop: it forces a look at the log,
so a session that silently skipped the protocol is discovered at the
first task boundary instead of never.

Loading a skill is not complete until you have queried the observation
log for OPEN observations naming it and read their bodies:
  find "C:/Users/VK/.claude/task-observer-workspace/skill-observations/observation-log" -maxdepth 1 \
    -name '*.md' -exec grep -l "skill:.*<skill-name>" {} +
(Use find, not a bare *.md glob. Under zsh an unmatched glob is an error,
so on an empty log the command never runs and the enclosing block aborts —
and 2>/dev/null does not help, because the redirection belongs to a
command that never starts. This is the first thing that fires on a fresh
install, in every session, for as long as the log is empty.)
Apply their insights to the current work — meaning: let them change what
you do in THIS task. Editing the skill file, or writing the rule into any
other file a later session reads, is acting on the observation and waits
for the review. See "Log, don't act" in SKILL.md: the test is whether the
action leaves a durable change outside the observation log. Run this at every skill load, however many skills load
in one session. The session-start scan does not cover it: that is a
frontmatter sweep over every observation at session start, this is a
body-level lookup for one skill at the moment its rules are applied.

The converse holds too: the grep, and any checkpoint line recording the
load, run only in the same batch as the Skill invocation, and take the
skill name from a load that has actually happened — never from a list of
skills you built to load. A checkpoint line written without the load is a
false record. Before writing to any file a skill reads at run time (a
state file), load that skill: a state file that describes itself is not a
substitute for the skill that owns it.

Whenever superpowers' writing-plans, subagent-driven-development, brainstorming or
test-driven-development loads, also load the user-owned companion skill
`superpowers-extras` in the same batch, if it is installed (staged by the
2026-10-17 observation review), and read its reference file for that host
skill before the host's first action.

The task-observer workspace for this project is:
  C:/Users/VK/.claude/task-observer-workspace
Every path the skill uses derives from that root and nothing else:
  C:/Users/VK/.claude/task-observer-workspace/skill-observations/observation-log/   (the log)
  C:/Users/VK/.claude/task-observer-workspace/skill-observations/cross-cutting-principles.md
  C:/Users/VK/.claude/task-observer-workspace/skill-updates/                        (staging root)
  C:/Users/VK/.claude/task-observer-workspace/skill-updates/PENDING.md              (staging manifest)
Never resolve any of them from the current working
directory — a cwd inside an ephemeral checkout (a git worktree, a temporary
clone) is torn down and takes the log with it. Never place the workspace
inside a skills-discovery directory or any path linked into one. If this
environment mints a separate project identity per checkout, or more than
one agent works this project, the pinned path above is the single shared
location; do not derive one per session, tool or project.

The user's repositories live under:
  [PROJECTS ROOT]
(the root the sibling check sweeps before declaring a skill absent;
observation-log.md, "Skill families and the sibling check").

A subagent dispatched by a session that already runs this protocol does
not run it again and does not write to the log. The controller observes,
because only it sees the whole task and its review; a subagent that
notices something worth logging says so in its final report, and the
controller writes it, running the id snippet per write. A start-up rule
in a project file reaches every agent the project ever dispatches.

An observation file comes into being only through
  bash "<skill directory>/scripts/new-observation.sh" <slug> "/c/Users/VK/.claude/task-observer-workspace"
which prints the path to write into (the helper rejects the C:/ drive-letter form of the same path, so it takes
the /c/ form here). Never by copying another file's
header or counting a listing — including on the turn after a
compaction, when the skill body is out of context.

## Knowledge vault (project memory)

`docs/` holds the knowledge vault, the project's memory: the user's standing rules, decisions, lessons learned,
history and backlog. Obsidian opens the whole repository as the vault (`.obsidian/` at the root, code folders
excluded), so `CLAUDE.md` and `README.md` link in too. `docs/` follows a numbered layout: `00 Home.md` (entry point,
links only), `01 Overview/`, `02 Architecture/` (with `Decisions/`), `03 Modules/` (with `Features/`, `Agents/`),
`04 Interfaces/`, `05 Data/`, `06 Operations/` (with `Knowledge/`, `Devices/`), `07 Development/` (with `Rules/`,
`Guides/`), `08 Project/` (`Backlog.md`, `History/`) and `99 Meta/`; `design/`, `superpowers/` and `wiki/` keep their
paths. Note types, frontmatter and query commands: `docs/99 Meta/Vault conventions.md`. Paths contain spaces: quote
them in shell commands.

- **Vault first, entered through the wiki.** For a question about the project, or context before a task, read
  `docs/wiki/index.md` and the one to three pages it names, then the authored notes on each page's `Vault:` line.
  Grep the rest of the vault (`grep -rli "<term>" docs --include=*.md`) only when the wiki has no page for the area or
  the page lists the point under `## Disagreements & open questions`. Before any task, obey every note in
  `docs/07 Development/Rules/` (index `docs/07 Development/Rules/Rules.md`), whatever the wiki says. Read code or git
  history after that; code and `CLAUDE.md` win over the authored vault, and the authored vault over the wiki.
- **Every change reaches every involved entity.** When code or an `.md` file is created, modified or removed, update
  every vault note that describes it — its feature, module, agent, decision, rule, guide, backlog and timeline notes —
  before reporting the work done. A change with no vault update is unfinished. Subagents report the entities they
  touched; the controller writes the vault, itself or by dispatching `vault-keeper` with that list.
- **After every compaction**, before resuming: a PostCompact hook saves the summary to
  `docs/08 Project/History/sessions/` (`status: to-distill`); distil each such note into the entity notes, then mark
  it `status: distilled` (`docs/07 Development/Rules/Save compaction summaries to the vault.md`).
- **Write in the same turn.** A preference the user states ("from now on", "always", "never") →
  `docs/07 Development/Rules/`; a product or design choice → `docs/02 Architecture/Decisions/`; a lesson learned the
  hard way → `docs/06 Operations/Knowledge/` (and a line in `Troubleshooting.md` when it has a symptom); a finished
  phase → `docs/08 Project/History/`, `History/Timeline.md` and `Changelog.md`; opened or closed work →
  `docs/08 Project/Backlog.md` (and `Roadmap.md` / `Known Issues.md` when it changes them). Update an existing note
  before adding one, mark replaced notes `status: superseded`, and add every note to its folder index.
- **Point, don't copy.** `.claude/rules/`, `.claude/agents/` and `.claude/skills/` stay where the harness loads them;
  specs and plans stay in `docs/superpowers/`. Vault notes link to them.

## Project Overview

**RollaMusicPlayer** is a feature-rich Android music player application built with modern Android development practices. The app focuses on providing an excellent local music playback experience with advanced features like equalizer, tag editing, and comprehensive library management.

## 🔒 Privacy Architecture (LAN sync only)

**RollaMusicPlayer is a privacy-first application.** The former offline rule was replaced on 2026-11-15 by "privacy first, LAN sync only" (`docs/07 Development/Rules/Privacy first, LAN sync only.md`): the only network traffic allowed is custom tag list sync with the paired PC (YouTubePlaylistService) on the home network. Design: `../docs/08 Project/Specs/2026-11-15-ntk-tag-sync-design.md` (NTK hub). All network code lives in `:core:sync` (pinned HTTPS client, discovery, pairing store, sync client; tag sync phases A–D, 2026-11-17 to 2026-11-27, `docs/03 Modules/core-sync.md`). `checkNoNetwork` allows `java.net`/`javax.net` imports only under `core/sync/src/`, and `checkReleaseManifestPermissions` fails the build on any release permission outside an exact allowlist (`app/build.gradle.kts`; `INTERNET` is on it), and `checkReleaseNetworkLibraries` fails on a network-library module in the release runtime classpath (except Coil's OkHttp; Coil's `ImageLoader` refuses `http`/`https` data). Roadmap: `docs/superpowers/plans/2026-11-17-tag-sync-roadmap.md`.

### Architectural Principles

1. **One network link only**: LAN tag sync with the paired PC over HTTPS (pinned certificate). No other networking.
2. **Local Data Only**: All data persistence uses local storage (Room database, DataStore, file system)
3. **Zero External Communication**: No analytics, crash reporting to external services, cloud services or online lookups
4. **Privacy by Design**: User data never leaves the device, except the tag lists sent to the user's own paired PC
5. **Minimal Permissions**: READ_MEDIA_AUDIO (Android 13+) or READ_EXTERNAL_STORAGE (older versions); INTERNET, for LAN tag sync with the paired PC only (`:core:sync`); ACCESS_NETWORK_STATE (install-time), so automatic tag syncs run on Wi-Fi only and WorkManager can wait for an unmetered network (tag sync phase D); POST_NOTIFICATIONS (Android 13+), for tag sync's file-update notification, asked after a pairing

### Data Storage Strategy

- **Music Files**: Accessed from device storage via MediaStore API
- **Library Database**: Room SQLite database for metadata indexing
- **Playlists**: Stored in local Room database
- **Equalizer Presets**: Stored in local Room database
- **Settings**: DataStore (Preferences) for app configuration and equalizer active-state
- **Artwork**: each track's own embedded picture, decoded once into a per-track cache in app-specific storage
  (`SongArtworkCache`, `cacheDir/song_art`); albums, artists and folders have no artwork and show the placeholder
- **Custom tags**: a track's tag and subtag IDs live in its own file's `ROLLA_TAGS` field (MP3, FLAC; M4A
  read-only); the two lists, per-list ID counters and the song links are in Room (v6; v7 adds a per-row read
  generation; v8 adds the tag sync state and the per-song file-update queue; v9 adds a hash of the lists last synced),
  rebuilt from the files by the library scan
- **Playback State**: The queue, current track, position, shuffle order and repeat mode are saved in Room (v5 `playback_queue`/`playback_state`) and restored, paused, on the next start; Play from a headset or Bluetooth resumes them without opening the app. A System UI media card that keeps the saved track after the process has died, with a Play that resumes the queue the same way, is designed for the stock-Android System UI (AOSP `MediaResumeListener`) and is **not yet device-verified** (`PlaybackService` is a `MediaLibraryService`; no library is browsable). On Samsung One UI (SM-S901B, Android 14) it is not delivered, because One UI never adds new apps to its media resume list, so on that phone the card disappears when the process dies

### Technical Implications

- **No Retrofit/OkHttp**: LAN sync uses the platform `HttpsURLConnection`; no HTTP client libraries in dependencies
- **No Firebase**: No analytics, crash reporting, or cloud services
- **No Third-Party SDKs**: Avoid SDKs that collect data or talk to the internet
- **Local Caching Only**: All caching strategies use device storage
- **Local-first UI**: Everything works without the PC; tag sync shows only a "last synced" line and a pending file-updates banner

## Tech Stack

- **Language**: Kotlin 2.2 (2.2.21, KSP2)
- **UI Framework**: Jetpack Compose with Material Design 3
- **Architecture**: MVVM (Model-View-ViewModel), multi-module (hybrid feature + core)
- **Build**: Gradle Kotlin DSL with version catalog + convention plugins (build-logic); AGP 8.13.2, Gradle 8.13, `compileSdk 36`
- **Visual style**: One UI–inspired dark (OLED black, blue accent, soft rounded surfaces). Binding spec: `docs/superpowers/specs/2026-10-06-oneui-redesign-design.md` §5–§6 (values) and `.claude/rules/ui-style-guide.md` (rules); tokens and the component kit are implemented in `:core:designsystem`
- **Audio Playback**: Media3 1.11.1 ExoPlayer
- **Database**: Room for local data persistence
- **Dependency Injection**: Hilt 2.57.2 (2.59.x needs AGP 9)
- **Coroutines**: For asynchronous operations
- **Media Session**: For playback control and notification integration
- **Foreground Service**: For background playback

## Core Features

### Essential Features
- **Works without any connection** - Only custom tag list sync uses the home network (paired PC)
- **Privacy Focused** - Zero data collection or external communication
- Local music file playback (MP3, FLAC, WAV, OGG, M4A, AAC)
- Complete playlist management (create, edit, delete, reorder)
- Shuffle and repeat modes (off, all, one)
- Background playback with notification controls
- Persistent playback queue across app restarts (restored paused; resumable from a headset or Bluetooth Play; a System UI media card that resumes it after the process has died is designed for the stock-Android System UI and not yet device-verified; Samsung One UI never adds new apps to its resume list, so it does not keep the card)

### Advanced Audio Features
- 8-band graphic equalizer (40Hz, 80Hz, 160Hz, 315Hz, 630Hz, 1.25kHz, 2.5kHz, 5kHz, 10kHz)
- Equalizer preset management (save/load custom presets)
- Gains-driven response curve visualization while adjusting (no live audio capture — a real
  `Visualizer` was deliberately rejected; it requires `RECORD_AUDIO`, which conflicts with the
  privacy-first positioning)

### Music Library Management
- Automatic music library scanning and indexing
- Metadata extraction and display
- Search across songs, albums, and artists (grouped results; substring match over Room)
- Per-track artwork: every track shows its own embedded picture (lists, Search, queue, mini-player, Now Playing,
  notification, lock screen, media card, widget); no picture shows the white note; albums, artists and folders always
  show the placeholder; the stock-Android resume card always shows the white note
- Full ID3 tag editing (title, artist, album, genre, year, track number, album artist, composer, artwork), with Change
  and Remove artwork (MP3, FLAC and M4A only); Set or Remove artwork for many tracks from the Tracks tab's selection ⋮
- Batch tag editing for multiple files
- Home: six tabs (Favourites · Playlists · Tracks · Albums · Artists · Folders) with a One UI A–Z fast-scroll rail
- Folders browsing (every folder that directly holds tracks) and Folder, Album and Artist detail screens, reached from
  the Home tabs, Search and Now Playing's ⋮

> A **custom user-defined tag system** was cut from v1.0, then asked for again on 2026-11-09 and built in four phases
> (2026-11-09 to 2026-11-12): tags and subtags stored in each file's `ROLLA_TAGS` field, assigned in the tag editors,
> managed (rename, delete, export/import) in Manage tags, shown as chips in track lists and on Now Playing, and found
> with Find tracks — see `docs/03 Modules/Features/Custom tags.md` and
> `docs/02 Architecture/Decisions/Custom tags live in the file's ROLLA_TAGS field.md`.

### Home Screen Widget
- The current track's own artwork (or the white note)
- Visual timeline/progress bar
- 15-second skip backward/forward buttons
- Previous/next track buttons
- Play/pause toggle
- Real-time updates during playback
- Tappable to open main app

## Project Structure

**Architecture: multi-module, hybrid feature + core (Now in Android style).** The app shell wires
everything; `:core:*` modules hold shared concerns; `:feature:*` modules hold one screen-area each.
See the `setup-modularization` skill for the full graph, convention plugins, and dependency rules.

```
:app                    # Application, MainActivity, NavHost wiring, DI root, app theme entry

:core
├── :core:model         # Domain models + enums (Song, Album, Artist, Playlist, ...). Pure Kotlin.
├── :core:common        # The library order (text/LibraryOrder.kt: indexLetter, sortedByLibraryName), shared by :core:data and :core:designsystem. Dispatcher qualifiers are still per module (e.g. CoreDataIoDispatcher, TagEditorIoDispatcher, WidgetIoDispatcher)
├── :core:database      # Room: entities, DAOs, migrations, MusicDatabase
├── :core:datastore     # DataStore: app settings (theme/dynamic color/speed/skip-silence), equalizer active-state, recent searches
├── :core:data          # Repositories + media scanner + the per-track artwork cache (SongArtworkCache)
├── :core:media         # Media3 PlaybackService (a MediaLibraryService), MediaSession, the queue (QueueState/QueuePublisher), queue save/restore, audio session, equalizer effect
├── :core:designsystem  # Theme (Color/Type/Shape) + model-agnostic components
├── :core:ui            # Model-aware shared composables (SongListItem, list rows, AlbumCard, FeatureCard, SongOptionsHost)
├── :core:tagio         # jaudiotagger IO shared below features: tag helpers, the ROLLA_TAGS custom-tag field (MP3, FLAC; M4A read-only)
├── :core:sync          # LAN tag sync with the paired PC: pinned HTTPS client, UDP discovery, pairing store (the only network code)
├── :core:permissions   # Runtime media permission gate + flow
└── :core:testing       # Fakes, fixtures, test rules

:feature
├── :feature:library    # Home tabs Tracks, Albums, Artists, Folders + Album, Artist and Folder detail screens (no Genres)
├── :feature:search     # Local search across the library
├── :feature:player     # Now Playing, mini-player, queue sheet
├── :feature:equalizer  # Equalizer screen (band sliders, presets UI)
├── :feature:playlists  # Favourites and Playlists tabs, playlist detail, smart playlists, reordering
├── :feature:tageditor  # ID3 read/write screen + scoped-storage consent
├── :feature:settings   # App settings
└── :feature:widget     # Glance home screen widget

:baselineprofile        # Macrobenchmark + Baseline Profile generator (test module)
build-logic/            # Convention plugins (included build)
```

**Dependency direction**: `:feature → :core → :core:model`. Features never depend on each other;
core never depends on a feature; no cycles. Cross-feature flows go through `:core:data` or navigation.

## Agents: who to dispatch when (`.claude/agents/`)

Delegate by name at these points of every change; each agent's file holds its steps:
1. Writing or changing Kotlin → the module agent when the change sits in one owned module (map below), otherwise
   `kotlin-developer` (cross-module work, `:core:sync`, `:core:common`). A one-file edit you may make yourself; steps
   3 to 5 still apply. Plan executions dispatch these agents as implementers, not `general-purpose`.
2. A Gradle task fails (compile, KSP/Room, Spotless, detekt, `checkNoNetwork`, a release check) → `gradle-build-fixer`,
   before anything else continues.
3. Implementing agents write their own tests first. A test-only task, or behaviour that landed without a test (your
   own one-file edit) → `test-writer`; after every code change, and whenever a test fails → `test-runner`.
4. A change is complete → `code-reviewer`, before every commit or merge and at the end of each plan task.
5. Before reporting the task done → `vault-keeper`, with the changed files and the entities the agents reported.

Agents report and never commit; check their claims against the build and test output before accepting them
(`docs/07 Development/Rules/Subagents run on Opus.md`). Vault note: `docs/03 Modules/Agents/Agents.md`.

### Agent ↔ Module Ownership (quick map)

- `:core:database`, `:core:datastore`, `:core:data` repositories → data-layer-agent · `:core:data` scanner →
  media-scanning-agent
- `:core:media` → audio-engineer · equalizer effect, presets and `:feature:equalizer` state and logic →
  equalizer-agent (a layout-only Equaliser change → ui-builder)
- `:core:designsystem` → m3-design-system-agent · `:core:ui` & `:feature:*` screens → ui-builder · motion →
  compose-animation-agent · recomposition audits → compose-performance-auditor
- `:core:permissions` → permissions-agent · `:feature:widget` → widget-agent
- `:feature:tageditor` IO and `:core:tagio` → tag-editor-agent · `:feature:*` and `:app` ViewModels (not the
  equalizer's) → viewmodel-architect
- `:app` NavHost + per-feature nav entries → navigation-agent · other `:app` files: their row in the Ownership map
  (`docs/03 Modules/Agents/Ownership map.md` § Cross-cutting)
- `:core:sync`, `:core:common` and cross-module work → kotlin-developer · `:core:testing` and new tests → test-writer
- `build-logic/`, root Gradle, version catalog, `:baselineprofile` (intended changes) → build-tooling-agent · a failing
  build → gradle-build-fixer · running and triaging tests → test-runner · review → code-reviewer
- `docs/` vault (not `docs/wiki/`) → vault-keeper: dispatch it before reporting done any task that changed code or docs
- `:core:model` is a shared contract — settle model names once (the codebase uses **`Song`**, not `Track`)

## Development history

v1.0 was built in Phases 0–8 (2026-06-29 to 2026-07-23; prompt docs in `docs/08 Project/History/v1-phases/`), the
One UI redesign in Phases 1–7 (2026-10-06 to 2026-11-04). See `docs/08 Project/History/Timeline.md` and, per version,
`docs/08 Project/Changelog.md`.

## Key Design Decisions

1. **Media3 over MediaPlayer**: Better API, more features, active development
2. **Jetpack Compose**: Modern UI toolkit, declarative approach
3. **MVVM Architecture**: Clear separation of concerns, testability
4. **Room Database**: Type-safe, compile-time verification
5. **Hilt for DI**: Official Android DI solution, good Compose integration
6. **Foreground Service**: Required for background playback on modern Android
7. **One UI–inspired dark design system**: True-black OLED, single blue accent, heavily rounded surfaces. Values in the redesign spec §5–§6, rules in `.claude/rules/ui-style-guide.md`, implemented as tokens and a component kit in `:core:designsystem`. All UI agents/skills build from these tokens and the kit — never hardcode colors, type, or shapes.

## Important Considerations

- **Network**: LAN tag sync with the paired PC only; every other feature works without connectivity
- **Privacy**: No analytics, no crash reporting to external services, no data collection
- **Local Storage**: All data stored on device; efficient caching and indexing strategies
- **Permissions**: READ_MEDIA_AUDIO (Android 13+), READ_EXTERNAL_STORAGE (older versions); POST_NOTIFICATIONS (13+) for tag sync's notification only; INTERNET and ACCESS_NETWORK_STATE (install-time) for LAN tag sync only
- **Scoped Storage**: Handle Android 10+ storage restrictions properly
- **Battery Optimization**: Proper service lifecycle management for background playback
- **Memory Management**: Efficient bitmap loading for artwork from the per-track cache
- **Audio Focus**: Handle audio focus changes properly for local playback
- **MediaSession**: Proper integration for system controls (no Android Auto streaming)

## Current Status

- **v1.0.0** shipped on `main` (2026-07-23). Detail: `docs/08 Project/History/v1.0 release.md`.
- **One UI redesign** Phases 1–7 complete on `feat/oneui-redesign` (last commit `15821b4`, pushed), waiting for the
  user's merge into `main`. Detail: `docs/08 Project/History/One UI redesign.md`.
- **Per-track artwork**: committed (`e129f3e`) and pushed on `feat/oneui-redesign` (2026-11-09), device-verified. Spec
  `docs/superpowers/specs/2026-11-08-per-track-artwork-design.md`, plan `docs/superpowers/plans/2026-11-08-per-track-artwork.md`,
  status `docs/03 Modules/Features/Per-track artwork.md`.
- **Custom tags** phase 1 of 4 (foundation: `:core:tagio`, Room v6, the scan's file pass, `CustomTagRepository`) built,
  reviewed, device-verified and committed (`dce76dd`, 2026-11-10) on `feat/oneui-redesign`. Phase 2 (assigning: the
  picker sheet, tags in the single and batch tag editors, Room v7) complete, device-walked and committed (`eb9ebcb`,
  2026-11-11). Phase 3 (managing: the Manage tags screen from Home ⋮ and the picker, rename, delete with file clean-up,
  export/import of the tag lists) complete, device-walked and committed (`7f26949`, 2026-11-12). Phase 4 (Find tracks,
  chips; the last phase, `docs/superpowers/plans/2026-11-12-custom-tags-phase4-finding.md`) complete and
  device-walked and committed (`1cb705b`, 2026-11-12). All four phases are on `feat/oneui-redesign`, pushed 2026-11-12. Spec
  `docs/superpowers/specs/2026-11-09-custom-tags-design.md`, roadmap `docs/superpowers/plans/2026-11-09-custom-tags-roadmap.md`,
  status `docs/03 Modules/Features/Custom tags.md`.
- **Tag sync with the PC** (NTK roadmap step 3) phases A–D are complete on `feat/tag-sync`, branched from
  `feat/oneui-redesign`. The branch is pushed and waits for the user's merge.
  - Phase A, the network foundation: `2eff352`.
  - Phase B, pair and sync by hand: `5a99b72`.
  - Phases C (file updates) and D (automatic syncs on Wi-Fi only): `68ce865`.
  - Phases B, C and D were walked with the real YPS.
  - Roadmap: `docs/superpowers/plans/2026-11-17-tag-sync-roadmap.md`.
  - Status: `docs/03 Modules/core-sync.md` and `docs/03 Modules/Features/Custom tags.md`.
- Backlog, review follow-ups and next steps: `docs/08 Project/Backlog.md`. History by date:
  `docs/08 Project/History/Timeline.md`.

**Last Updated**: 2026-12-05 (lifecycle agents and the Agents dispatch section; tag sync phases A–D complete on
`feat/tag-sync`)

## Notes

- Target Android API: 24 (Android 7.0) minimum, 34 (Android 14) target, compile 36
- Use Material Design 3 components throughout
- Follow Kotlin coding conventions
- Write unit tests for business logic
- Use Coil for image loading
- Implement proper error handling and user feedback

## Knowledge wiki (Karpathy LLM-wiki pattern)

`docs/wiki/` is an LLM-maintained knowledge base about this project, viewed in Obsidian inside the repository vault
(the "Karpathy LLM Wiki" plugin is installed in the root `.obsidian/` with `wikiFolder: docs/wiki`). The plugin or Claude Code writes it; humans read
it. Operations: `/wiki-ingest`, `/wiki-query`, `/wiki-lint` (in `.claude/commands/`) or the plugin's Ingest, Query wiki
and Lint wiki. It is a derived view; the rest of `docs/` stays the authored record ("Knowledge vault" above).

### Layers
- **Raw sources (read-only during wiki work — never edit them as part of a wiki operation):**
  `CLAUDE.md`, `docs/03 Modules/Agents/Ownership map.md` (formerly `OWNERSHIP.md`), `README.md`,
  `docs/08 Project/History/v1-phases/PHASE*.md`, `docs/superpowers/specs/*.md`, `docs/superpowers/plans/*.md`,
  `.claude/rules/*.md`, `.claude/agents/*.md`, `.claude/skills/*/SKILL.md`. The code itself is the final authority.
- **Wiki:** `docs/wiki/` — `sources/` (one page per raw doc), `entities/` (concrete things: modules,
  classes, screens, routes, agents, DB tables), `concepts/` (decisions, patterns, rules, rejected
  alternatives), `answers/` (filed query answers), plus `index.md` and `log.md`.
- **Schema:** this section.

### Page format
- Filename: kebab-case, unique across the whole `docs/` vault, because Obsidian resolves `[[links]]` by name. Module
  pages are `module-<name>.md` (`module-core-media.md`), since the vault's own module notes use the bare names.
- Frontmatter:
  ```yaml
  ---
  type: source | entity | concept | answer
  summary: One sentence saying what this page is.
  aliases: [AlbumArtworkCacheImpl]
  tags: [module, media]
  sources: ["[[claude-md]]", "[[phase8-polish-release]]"]
  updated: YYYY-MM-DD
  ---
  ```
- Body: `# Title`, the summary repeated as the first line, then content. Link every mention of
  another wiki page with `[[slug]]`. End with `## Related` (links) and, when needed,
  `## Disagreements & open questions`. The last line of `## Related` on an entity or concept page is
  `Vault: [[note]], …`: the authored vault notes the page summarises (its module, feature or agent note, the decisions
  behind it, the knowledge notes about it).
- Use the vocabulary in `.claude/rules/model-vocabulary.md` (`Song`, never `Track`).

### Rules
1. **Extend, don't duplicate.** Before creating a page, check `docs/wiki/index.md` and grep `docs/wiki/`
   for the name and its aliases. Update the existing page if there is one.
2. **Rewrite, don't append.** Keep each page a coherent current summary, not a changelog.
3. **Never silently overwrite a conflict.** Record both claims with their sources under
   `## Disagreements & open questions`. If the code can settle it, check the code and say which
   claim is right (cite the file path).
4. **Never hand-edit wiki pages.** The only manual edit is `reviewed: true` in a curated page's frontmatter; such a
   page is protected: don't edit it, propose changes in chat instead.
5. **Code and CLAUDE.md win.** The wiki is a derived view; when it disagrees with them, the wiki
   is wrong.
6. Every operation updates `docs/wiki/index.md` (if pages changed) and appends to `docs/wiki/log.md` as
   `## [YYYY-MM-DD] ingest | Title` (or `query` / `lint`) followed by bullets.
7. Wiki operations never touch code, build files, or raw sources.
8. **Keep it current.** After each phase or major commit, ingest that phase's doc. File a good query answer back as
   a page in `answers/`. Run lint before starting each new phase, and review its counts before applying fixes (in the
   plugin, before "Smart Fix All").

### For other agents
For project context, take the route in "Knowledge vault" → "Vault first, entered through the wiki": `index.md`, the
pages it names, their `Vault:` lines, and a vault grep only when the wiki has no page.