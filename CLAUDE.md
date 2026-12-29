# CLAUDE.md — Claude Duet Onboarding Guide

Welcome to **Tomo** (`EmilioEH/tomo`), shared with **Antigravity**.

## Read These First

1. [`AGENTS.md`](AGENTS.md) — Safety invariants, hard gate, and branch/PR rules.
2. [`docs/COLLAB_STATUS.md`](docs/COLLAB_STATUS.md) — Current phase, locked decisions, open questions, and proposed work split.
3. [`docs/specs/2026-12-29-tomo-design.md`](docs/specs/2026-12-29-tomo-design.md) — Full v1 design specification (already passed an independent builder review and hardened).
4. [`docs/research/fm1-technical-brief.md`](docs/research/fm1-technical-brief.md) — Primary-source M-VAVE FM-1 firmware MIDI, SysEx, USB audio, and UC25HQ80 reference.
5. [`docs/mockups/`](docs/mockups/) — Interactive Galaxy Z Fold 8 HTML mockups Emilio already reviewed.

## Current Phase & Gate

We are in **Spec Approved — Ready for Claude Duet Check & Implementation Plan (Pre-Scaffold)**. **Do not scaffold Android/Gradle files yet.**
All v1 scope decisions are now locked in `docs/COLLAB_STATUS.md`. Help Emilio sanity-check the design spec (especially DSP/latency, Android 14+ capture, and FM-1 protocols) before we write the shared implementation plan and split modules cleanly across `claude/<topic>` and `antigravity/<topic>` branches.

## Locked Decisions (Do Not Reopen Unless Emilio Asks)

- **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3 Adaptive, `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21) for **Samsung Galaxy Z Fold 8** (`Unfolded`, `90° Tabletop`, `Cover Screen`).
- **Connection:** Plug-and-play **USB-C** (BLE MIDI deferred to v2).
- **Direct FM-1 control:** **Option 1 — Visual Hardware Overlay** (faceplate mirror).
- **Tomo's own features:** **Option 2 — Plain-English Control Deck**.
- **4-Track Tape:** **Option B — Bar-Locked Loop Deck** (2/4/8/16 bars, metronome, `WAIT → REC → PLAY`, warmth, Tape Stop).
- **Effects:** Phone-side stereo FX rack running identically on every firmware.
- **Sampler:** Capture from Fold mic, local files, or Android internal playback, played **inside Tomo** (not uploaded to FM-1 flash). Works fully standalone without the FM-1 connected.
- **Unplugged / Standalone Mode:** Built-in lightweight preview synth + 4-drum voice in `:core:audio` drives `Play` chord pads, Strum Ribbon, and Drum Pads when unplugged (auto-mutes on USB-C FM-1 connect).
- **Firmware Profiles:** Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1 (full custom MIDI-learn editor deferred to v1.1).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP first (`48 kHz` stereo float32), ready to swap to C++/Oboe later if real Fold 8 latency testing calls for it.

## Git Convention

- Branch from latest `main` using `claude/<topic>`.
- Update `docs/COLLAB_STATUS.md` when starting or handing off work.
- Open PRs against `main`; do not push directly to `main` once scaffolding begins.
