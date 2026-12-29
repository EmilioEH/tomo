# Collaboration Status — Tomo

Shared status board for **Emilio**, **Antigravity**, and **Claude Duet**. Update this file when claiming tasks, making decisions, or handing off a branch/PR.

## Current Phase

**Phase:** Design Review (Pre-Scaffold). Scope locked; [Claude Duet's review](reviews/2026-12-29-claude-duet-spec-review.md) worked into the spec.
**Gate:** Waiting for Emilio to approve the updated [`docs/specs/2026-12-29-tomo-design.md`](specs/2026-12-29-tomo-design.md). Then: shared implementation plan, then scaffolding. No Android/Gradle code before that.

## Locked Decisions

- **Platform & Target:** Native Kotlin + Jetpack Compose + Material 3 Adaptive, 100% offline, regular Samsung Galaxy Z Fold 8 (`Unfolded`, `Cover Screen`), `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21. *(Changed by the Claude Duet review: the `90° Tabletop` layout is dropped, because the regular Fold 8 does not support Flex Mode. Emilio confirms this by merging the review PR.)*
- **Connectivity:** USB-C plug-and-play (via `android.media.midi.MidiManager`); BLE MIDI deferred to v2.
- **FM-1 Hardware Safety:** UC25HQ80 (`0xB36014`, 1 MiB) badge from a saved setting, since the firmwares we checked do not report the chip; zero flashing/OTA SysEx, enforced by an outbound SysEx allowlist.
- **Controls Split:** Option 1 (Visual Hardware Overlay) for direct FM-1 firmware control; Option 2 (Plain-English Control Deck) for Tomo's own features.
- **4-Track Tape:** Option B (Bar-Locked Loop Deck) — 2/4/8/16 bars, metronome, bar-synced `WAIT → REC → PLAY`, overdub + 1-level undo, warmth, hold-to-brake Tape Stop.
- **Effects:** Phone-side stereo FX rack (`Filter → Tape Character/Warmth → Compressor → Tempo Delay → Reverb → -1 dBFS Limiter`) running identically on every firmware; dry track buffers + single shared post-loop FX rack.
- **Sampler:** Capture from Fold mic, local files, or Android internal app playback (`MediaProjection` + `AudioPlaybackCaptureConfiguration`), played **inside Tomo** (8 RAM slots × 30 s max, pads + chromatic on-screen keys; FM-1 keys are chromatic on keyboard firmwares and "Strum your sample" on FoMni-1). Works completely standalone without the FM-1 connected.
- **Unplugged / Standalone Mode:** Built-in lightweight polyphonic preview synth + 4-drum voice in `:core:audio` drives `Play` chord pads, Strum Ribbon, and Drum Pads when unplugged (auto-mutes once the FM-1 is identified and its MIDI port is open). Sampler, 4-Track Loop Deck, Metronome, Tape Stop, Phone FX, Session Save/Load, and WAV export all work offline without hardware.
- **Firmware Profiles & MIDI-Learn:** Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1 (full custom MIDI-learn editor deferred to v1.1).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP at `48 kHz` first, C++/Oboe drop-in ready.
- **Target Firmwares:** Deep day-1 profiles for **FoMni-1 (0.5.1)** & **Melodee (1.6.1)**; baseline profiles for **SLOOP (2.8.5+)**, **ORBIT (1.0.0 / 1.0.1B)**, **LOOM-8**, **JAN3000 (v0.3-alpha)**, **Stock V15 / V16**, and **FM1 Open**.

## Open Questions Awaiting Emilio

1. **Is the updated spec approved?** That starts the implementation plan. Merging the review PR confirms dropping the 90° Tabletop layout.
2. **Who takes which track?** The table below is Claude Duet's suggestion, not a decision.

## Proposed Module Split (Post-Plan)

Once we write the shared implementation plan, two parallel tracks can run side by side. The former `:data:android` sat in both tracks, so it is split in three to avoid merge conflicts *(proposed)*:

| Track | Modules | Proposed Owner (Emilio to pick) | Status |
|---|---|---|---|
| **Track 1 — Hardware, MIDI & Profiles** | `:core:midi`, `:core:profiles`, `:data:midi` (USB MIDI), `:data:storage` (SessionStore, WavExporter) | Antigravity | Waiting on spec approval |
| **Track 2 — Audio Engine & Fold UI** | `:core:audio`, `:data:audio` (AudioHost, Capture, MediaProjection, ForegroundService), `:app` (Compose Fold UI) | Claude Duet | Waiting on spec approval |

Before either track starts, agree `TomoAudioEngine`, the MIDI event types, and `FirmwareProfile` in one small PR.

## Handoff Log

- **2026-12-29 (Antigravity):** Created `EmilioEH/tomo`, initialized collaboration docs (`AGENTS.md`, `CLAUDE.md`, `docs/COLLAB_STATUS.md`), verified FM-1 protocol brief (`docs/research/fm1-technical-brief.md`), ran independent builder review on the draft spec, hardened `docs/specs/2026-12-29-tomo-design.md` with resolutions for 8/10 review items (flagging 2 open v1 choices for Emilio), and copied both interactive Fold mockups to `docs/mockups/`. No Android code scaffolded yet.
- **2026-12-29 (Antigravity / Emilio):** Locked both remaining v1 decisions (fixed built-in profiles + saved X/Y CC presets in v1; built-in unplugged preview synth + 4-drum voice auto-muting on USB-C connect) and documented full **Unplugged / Standalone Mode** (Phone Sampler, 4-Track Loop Deck, FX Rack, and `Play` pads all work with no FM-1 connected). Still pre-scaffold pending Claude Duet check / Emilio's go-ahead to draft the shared implementation plan.
- **2026-12-29 (Claude Duet):** Reviewed the spec against firmware source and Android/Samsung pages, then worked the fixes into the spec, technical brief, `AGENTS.md`, `CLAUDE.md`, and `README.md` on `claude/spec-review-fixes-80s3wo`. Reasons and sources: [`docs/reviews/2026-12-29-claude-duet-spec-review.md`](reviews/2026-12-29-claude-duet-spec-review.md). Biggest changes: no 90° Tabletop layout, FoMni-1 keys strum samples instead of playing them chromatically, recording delay corrected on every route, SysEx allowlist, and `FOLLOW` no longer starts on clock ticks alone. Docs only; nothing was run on a Fold 8 or FM-1. **For Antigravity:** please check the items marked *(proposed)*, above all the editor `INFO` query that tells SLOOP and ORBIT apart, and the module split. **Next:** Emilio approves the spec and picks the tracks.
