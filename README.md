# Tomo

> **Status:** Build plan written. App code starts once the plan is on `main` (no Android/Gradle code yet).

**Tomo** (Japanese for "companion" / "friend") is a 100% offline, live Android playing companion for the **M-VAVE FM-1** pocket synthesizer on the **Samsung Galaxy Z Fold 8**.

It is designed for someone with limited synth/keyboard experience and to be joyful when co-playing with a 3-year-old: plug in the FM-1 over USB-C and it just works.

## Core Concept

- **Direct FM-1 control (Option 1 — Visual Hardware Overlay):** Mirrors the FM-1's physical knobs, remapped buttons, and 27 keys, relabeled live for whichever firmware is connected.
- **Tomo's own features (Option 2 — Plain-English Touch Deck):**
  - **Instant Tap-to-Play:** Big, mistake-proof chord pads, FoMni harp strum ribbon, scale/drum pads, and LOOM-8 throws.
  - **4-Track Bar-Locked Loop Deck (Option B):** 2/4/8/16-bar beat-synced cassette pads with metronome, bar-locked punch-in (`WAIT → REC → PLAY`), overdub + 1-level undo, warmth, and hold-to-brake Tape Stop.
  - **Phone FX Rack:** Shared stereo post-loop effects (Filter, Tape Character/Warmth, Compressor, Tempo Delay, Reverb, `-1 dBFS` limiter).
  - **Built-in Phone Sampler:** Capture from Fold mic, local audio files, or capturable Android app playback, trim, and play inside Tomo from pads, on-screen keys, or the FM-1's keys (chromatic on keyboard firmwares, "Strum your sample" on FoMni-1).
- **Fold-first UX:** Dedicated layouts for **Unfolded** and **Cover Screen**, plus 1-tap **Kid Lock**.

## Repository Guide

- [`AGENTS.md`](AGENTS.md) — Shared rules, hardware safety invariants, and multi-agent git workflow (Antigravity + Claude Duet)
- [`CLAUDE.md`](CLAUDE.md) — Quick onboarding guide for Claude Duet
- [`docs/COLLAB_STATUS.md`](docs/COLLAB_STATUS.md) — Live coordination status, open questions, and handoff log
- [`docs/specs/2026-12-29-tomo-design.md`](docs/specs/2026-12-29-tomo-design.md) — Full v1 Design Specification
- [`docs/plans/`](docs/plans/2026-12-29-tomo-build-plan.md) — Shared build plan, plus one task list per builder
- [`docs/research/fm1-technical-brief.md`](docs/research/fm1-technical-brief.md) — Verified M-VAVE FM-1 firmware MIDI, SysEx, USB audio, and UC25HQ80 flash reference
- [`docs/reviews/`](docs/reviews/2026-12-29-claude-duet-spec-review.md) — Claude Duet's spec review, with sources
- [`docs/mockups/`](docs/mockups/) — Interactive Galaxy Z Fold 8 HTML mockups ([tape modes](docs/mockups/tomo_tape_modes.html), [controls comparison](docs/mockups/tomo_controls_modes.html)). Their 90° Tabletop view is retired.
- [`docs/design/`](docs/design/README.md) — Tomo's approved look: pictures of every page, colors, shapes, words, movement, app icon
