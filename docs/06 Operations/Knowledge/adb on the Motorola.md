---
type: knowledge
status: active
date: 2026-11-08
source: "device sessions 2026-10-21 to 2026-11-08"
tags: [device, adb, testing]
related: ["[[Knowledge]]", "[[Motorola edge 70]]", "[[Device safety]]"]
---

# adb on the Motorola

- **adb isn't on PATH** in Git Bash: use `"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"`.
- **Path mangling:** Git Bash rewrites `/storage/...` arguments. Set `MSYS_NO_PATHCONV=1` for `adb pull`/`shell`
  paths.
- **Long-press drags don't work:** adb-injected long-press drags don't start Compose
  `detectDragGesturesAfterLongPress` (`input motionevent` and `input draganddrop` both fail). Ask the user's finger
  for drag checks.
- **`uiautomator dump` fails** ("could not get idle state") while the mini-player marquee runs. Tap by screenshot
  coordinates (3.0 px/dp).
- **`am kill` only ends a cached process.** Right after Home the app isn't cached yet; wait ≈15 s (procState 15).
  Swiping from Recents leaves it cached but discards saved instance state (the tab resets by design).
- **WorkManager periodic work can't be forced** (tag sync phase D walk, 2026-11-26). It shows in
  `dumpsys jobscheduler` as `androidx.work.systemjobscheduler:u0a453/<id>`; the id changes after every run.
  `cmd jobscheduler run -f -n androidx.work.systemjobscheduler com.rolla.musicplayer <id>` (flags before the package)
  starts the job, but WorkManager refuses periodic work run early ("executed before schedule"). Wait for the natural
  run.
- **Android 16 blocks network for a cached background process** once its job ends: a request the app sends after
  the worker returns fails with `IOException` (found by the phase D walk, W1 in [[core-sync]]).
- **Logcat keeps only a few hours,** and a lost USB link loses what you didn't read. For a long wait, stream it to a
  file (`adb logcat -v time -s <tags> > file`) so the lines up to the disconnect are kept.
- **Read-only probes that work:**
  - `content query --uri content://media/external/audio/media --projection _id:title:album:album_id:_data`
  - `content read --uri <content uri> > file`
  - `adb pull <file>`
