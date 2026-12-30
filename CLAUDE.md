# CLAUDE.md — Claude Duet Onboarding Guide

Welcome to **Tomo** (`EmilioEH/tomo`), shared with **Antigravity**.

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

The build plan is written. **Do not scaffold Android/Gradle files until it is on `main`**: Emilio's yes to merging it is his approval. Then Stage 1 starts with Antigravity's task A1, followed by your C1.
You own the sound (`core/audio`, `data/audio`) and all the screens (`app`). Antigravity owns everything that talks to the FM-1, plus saving. `docs/COLLAB_STATUS.md` has the current state.

## Locked Decisions (Do Not Reopen Unless Emilio Asks)

- **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3 Adaptive, `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21) for the regular **Samsung Galaxy Z Fold 8** (`Unfolded`, `Cover Screen`). No 90° Tabletop layout, because this model does not support Flex Mode.
- **Connection:** Plug-and-play **USB-C** (BLE MIDI deferred to v2).
- **Direct FM-1 control:** **Option 1 — Visual Hardware Overlay** (faceplate mirror).
- **Tomo's own features:** **Option 2 — Plain-English Control Deck**.
- **Groove** (took the place of the `Tape` page on Emilio's word, 2026-12-29, and is `Arrange` on the Play page since 2026-12-30, see the [three pages plan](docs/plans/2026-12-30-three-pages.md)): four parts, each tapped in, played live or recorded. What he plays loops exactly as he played it; tidying is optional, afterwards and by ear. Recordings keep the rules of the Bar-Locked Loop Deck (2/4/8/16 bars, metronome, `WAIT → REC → PLAY`, warmth, Tape Stop). See the [Groove plan](docs/plans/2026-12-30-groove.md).
- **Effects:** Phone-side stereo FX rack running identically on every firmware.
- **Sampler:** Capture from Fold mic, local files, or Android internal playback, played **inside Tomo** (not uploaded to FM-1 flash). FM-1 keys play samples chromatically on keyboard firmwares and as "Strum your sample" on FoMni-1. Works fully standalone without the FM-1 connected.
- **Unplugged / Standalone Mode:** Built-in lightweight preview synth + 4-drum voice in `:core:audio` drives `Play` chord pads, Strum Ribbon, and Drum Pads when unplugged (auto-mutes once the FM-1 is identified and its MIDI port is open).
- **Firmware Profiles:** Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1 (full custom MIDI-learn editor deferred to v1.1).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP first (`48 kHz` stereo float32), ready to swap to C++/Oboe later if real Fold 8 testing calls for it.

## Git Convention

- Branch from latest `main` using `claude/<topic>`.
- Update `docs/COLLAB_STATUS.md` when starting or handing off work.
- Open PRs against `main`; do not push directly to `main`. Who merges what is in `AGENTS.md`.
