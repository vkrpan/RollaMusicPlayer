---
type: index
tags: [index, decisions]
related: ["[[00 Home]]", "[[Ledgers]]"]
---

# Decisions

Product and architecture decisions, newest area first. Small execution-time rulings live in [[Ledgers]]. Query:
`grep -rl "^type: decision" docs | xargs grep -l "^status: active"`.

Each decision carries an `adr:` number (ADR-001 … in date order); the next one takes the next number.

## Agents (2026-12)
- [[Lifecycle agents beside module owners]] (ADR-031, 2026-12-05)

## Tag sync (2026-11-15)
- [[Network is allowed for LAN tag sync only]] (ADR-028)
- [[The app asks for notification permission after pairing]] (ADR-029, 2026-11-26)
- [[A tag deleted on the phone is stripped from its files at once]] (ADR-030, 2026-12-02, NTK-KI-14)

## Vault (2026-11)
- [[Numbered vault structure]] (ADR-027)

## Artwork (2026-11-08)
- [[Artwork comes from the track's own file]]
- [[Albums, artists and folders show the placeholder]]
- [[Set artwork for many tracks from the selection menu]]
- [[LLM wiki beside the vault]]
- [[Album artwork disk cache]] — superseded

## One UI redesign (2026-10)
- [[One UI redesign decisions]] — the user's kickoff, Phase 3 and Phase 4a calls
- [[Home replaces the bottom navigation]]
- [[Touch-target exceptions]]
- [[One library order]]
- [[Unknown artists show as Unknown]]
- [[Calibration tolerances]]
- [[Widget design rules]]

## Playback platform (2026-10)
- [[Playback queue restore]]
- [[Media3 1.11 upgrade]]
- [[Panel resume targets stock Android]]

## v1.0 (2026-06 to 2026-07)
- [[Tech stack choices]]
- [[Multi-module architecture]]
- [[Equaliser visualizer rejected]]
- [[Settings toggles rejected]]
- [[Search uses LIKE, not FTS4]]
- [[Artists are identified by name]]
- [[Tag writes go through a cache copy]]
- [[Release build fails on INTERNET permission]]
- [[Release ships unsigned without a signing config]]
- [[Custom tag system is cut]] (superseded 2026-11-09)
- [[Custom tags live in the file's ROLLA_TAGS field]]
