# CLAUDE.md — Claude Duet Onboarding Guide

Welcome to **Tomo** (`EmilioEH/tomo`). Emilio stopped using Antigravity on 2026-12-30, so all of it is Claude Duet's.

## Read These First

1. [`AGENTS.md`](AGENTS.md) — Safety invariants, hard gate, and branch/PR rules.
2. [`docs/COLLAB_STATUS.md`](docs/COLLAB_STATUS.md) — Current phase, locked decisions, open questions, and proposed work split.
3. [`docs/specs/2026-12-29-tomo-design.md`](docs/specs/2026-12-29-tomo-design.md) — Full v1 design specification (passed an independent builder review, then updated from Claude Duet's review).
4. [`docs/plans/2026-12-29-tomo-build-plan.md`](docs/plans/2026-12-29-tomo-build-plan.md) — Shared build plan: stages, ownership, shared types. Your tasks: [`2026-12-29-tasks-claude.md`](docs/plans/2026-12-29-tasks-claude.md).
5. [`docs/research/fm1-technical-brief.md`](docs/research/fm1-technical-brief.md) — Primary-source M-VAVE FM-1 firmware MIDI, SysEx, USB audio, and UC25HQ80 reference.
6. [`docs/reviews/2026-12-29-claude-duet-spec-review.md`](docs/reviews/2026-12-29-claude-duet-spec-review.md) — The review behind the latest spec changes, with sources.
7. [`docs/design/`](docs/design/README.md) — Tomo's approved look: pictures of every page, colors, shapes, on-screen words, movement, app icon, and what is not drawn yet.
8. [`docs/mockups/`](docs/mockups/) — Interactive Galaxy Z Fold 8 HTML mockups Emilio already reviewed. Their 90° Tabletop view is retired.

## Current Phase & Gate

The app is built and grows from Emilio's feedback. You may work in every folder. `docs/COLLAB_STATUS.md` has the current state, and who has which task.

## Locked Decisions (Do Not Reopen Unless Emilio Asks)

- **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3 Adaptive, `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21) for the regular **Samsung Galaxy Z Fold 8** (`Unfolded`, `Cover Screen`). No 90° Tabletop layout, because this model does not support Flex Mode.
- **Connection:** Plug-and-play **USB-C** (BLE MIDI deferred to v2).
- **Direct FM-1 control:** **Option 1 — Visual Hardware Overlay** (faceplate mirror).
- **Tomo's own features:** **Option 2 — Plain-English Control Deck**.
- **Groove** (took the place of the `Tape` page on Emilio's word, 2026-12-29, and is the `Arrange` tab since 2026-12-31, see [one frame](docs/plans/2026-12-31-one-frame.md)): four parts, each tapped in, played live or recorded. What he plays loops exactly as he played it; tidying is optional, afterwards and by ear. Recordings keep the rules of the Bar-Locked Loop Deck (2/4/8/16 bars, metronome, `WAIT → REC → PLAY`, warmth). Tape Stop is gone on his word, 2026-12-31. See the [Groove plan](docs/plans/2026-12-30-groove.md).
- **Frame:** Tabs `Play`, `Arrange`, `Sample`, `Songs`, `FM-1`; a small Tomo in line with them; the tracks in one row above the timeline, to show or hide (his "Lgtm. Let's try it", 2026-12-31); one timeline; play, record, key, progression, tempo and the mixer at the foot of every page. What he makes is a song, its versions are `Part A` to `D`, and "jam" is only a verb in what he reads.
- **Effects:** Phone-side stereo FX rack running identically on every firmware.
- **Sampler:** Capture from Fold mic, local files, or Android internal playback, played **inside Tomo** (not uploaded to FM-1 flash). FM-1 keys play samples chromatically on keyboard firmwares and as "Strum your sample" on FoMni-1. Works fully standalone without the FM-1 connected.
- **Unplugged / Standalone Mode:** Built-in lightweight preview synth + 4-drum voice in `:core:audio` drives `Play` chord pads, Strum Ribbon, and Drum Pads when unplugged (auto-mutes once the FM-1 is identified and its MIDI port is open).
- **Firmware Profiles:** Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1 (full custom MIDI-learn editor deferred to v1.1).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP first (`48 kHz` stereo float32), ready to swap to C++/Oboe later if real Fold 8 testing calls for it.

## Git Convention

- Branch from latest `main` using `claude/<topic>`.
- Update `docs/COLLAB_STATUS.md` when starting or handing off work.
- Open PRs against `main`; do not push directly to `main`. Who merges what is in `AGENTS.md`.
