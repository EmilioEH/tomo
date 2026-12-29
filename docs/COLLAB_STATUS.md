# Collaboration Status — Tomo

Shared status board for **Emilio**, **Antigravity**, and **Claude Duet**. Update this file when claiming tasks, making decisions, or handing off a branch/PR.

## Current Phase

**Phase:** Design Review (Pre-Scaffold)
**Gate:** Waiting for Emilio to approve [`docs/specs/2026-12-29-tomo-design.md`](specs/2026-12-29-tomo-design.md) and answer the 2 open questions below before writing any Android/Gradle code.

## Locked Decisions

- **Platform & Target:** Native Kotlin + Jetpack Compose + Material 3 Adaptive, 100% offline, Samsung Galaxy Z Fold 8 (`Unfolded`, `90° Tabletop`, `Cover Screen`), `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21.
- **Connectivity:** USB-C plug-and-play (via `android.media.midi.MidiManager`); BLE MIDI deferred to v2.
- **FM-1 Hardware Safety:** UC25HQ80 (`0xB36014`, 1 MiB) passive badge only; zero flashing/OTA SysEx (`F0 22 24 35 ... F7` blocked).
- **Controls Split:** Option 1 (Visual Hardware Overlay) for direct FM-1 firmware control; Option 2 (Plain-English Control Deck) for Tomo's own features.
- **4-Track Tape:** Option B (Bar-Locked Loop Deck) — 2/4/8/16 bars, metronome, bar-synced `WAIT → REC → PLAY`, overdub + 1-level undo, warmth, hold-to-brake Tape Stop.
- **Effects:** Phone-side stereo FX rack (`Filter → Tape Character/Warmth → Compressor → Tempo Delay → Reverb → -1 dBFS Limiter`) running identically on every firmware; dry track buffers + single shared post-loop FX rack.
- **Sampler:** Capture from Fold mic, local files, or Android internal app playback (`MediaProjection` + `AudioPlaybackCaptureConfiguration`), played **inside Tomo** (8 RAM slots × 30 s max, pad + chromatic FM-1 keys).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP at `48 kHz` first, C++/Oboe drop-in ready.
- **Target Firmwares:** Deep day-1 profiles for **FoMni-1 (0.5.1)** & **Melodee (1.6.1)**; baseline profiles for **SLOOP (2.8.5+)**, **ORBIT (1.0.0 / 1.0.1B)**, **LOOM-8**, **JAN3000 (v0.3-alpha)**, **Stock V15 / V16**, and **FM1 Open**.

## Open Questions Awaiting Emilio

1. **Custom MIDI-Learn UI in v1?** (Spec §5 / Builder Check #8)
   - *Our recommendation:* **Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1** (deferring a full user MIDI-learn editor to v1.1).
2. **Unplugged Preview Synth on `Play` pads?** (Spec §5 / Builder Check #9)
   - *Our recommendation:* **Include a tiny built-in preview synth + 4-drum voice in `:core:audio`** so `Play` chord pads and the Strum Ribbon make sound when unplugged (auto-mutes when the FM-1 is connected).

## Proposed Module Split (Post-Approval)

Once Emilio approves the spec and an implementation plan is written, two clean parallel tracks avoid merge conflicts:

| Track | Modules | Suggested Owner | Status |
|---|---|---|---|
| **Track 1 — Hardware, MIDI & Profiles** | `:core:midi`, `:core:profiles`, `:data:android` (USB MIDI, SessionStore, WavExporter) | TBD (Antigravity or Claude Duet) | Waiting on approval |
| **Track 2 — Audio Engine & Fold UI** | `:core:audio`, `:data:android` (AudioHost, Capture, MediaProjection, ForegroundService), `:app` (Compose Fold UI) | TBD (Antigravity or Claude Duet) | Waiting on approval |

## Handoff Log

- **2026-12-29 (Antigravity):** Created `EmilioEH/tomo`, initialized collaboration docs (`AGENTS.md`, `CLAUDE.md`, `docs/COLLAB_STATUS.md`), verified FM-1 protocol brief (`docs/research/fm1-technical-brief.md`), ran independent builder review on the draft spec, hardened `docs/specs/2026-12-29-tomo-design.md` with resolutions for 8/10 review items (flagging 2 open v1 choices for Emilio), and copied both interactive Fold mockups to `docs/mockups/`. No Android code scaffolded yet.
