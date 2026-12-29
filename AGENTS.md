# AGENTS.md — Shared Instructions for Tomo

These rules apply to **all coding agents** working in `EmilioEH/tomo` (Antigravity, Claude Duet, and others).

## Current Gate (STOP Before Scaffolding)

**Do NOT scaffold Android/Gradle code, add dependencies, or create app modules yet.**
Emilio has approved [`docs/specs/2026-12-29-tomo-design.md`](docs/specs/2026-12-29-tomo-design.md) and locked all v1 scope decisions (see [`docs/COLLAB_STATUS.md`](docs/COLLAB_STATUS.md)). The next step after Claude Duet's spec review (or Emilio's go-ahead) is writing the shared implementation plan before scaffolding. Docs, review feedback, and research refinements are welcome now.

## Hardware & Platform Safety Invariants

1. **User's FM-1 hardware:** Newer **UC25HQ80** SPI NOR flash (**JEDEC `0xB36014`, 1 MiB**), distinct from earlier Puya `P25Q80` (`0x856014`). Stock backup is official V15 (`FM-1_015`).
2. **NO firmware flashing / OTA SysEx ever:** Tomo is a live companion, never a flasher. Enforce an outbound SysEx safety filter in `:core:midi` that **drops** any message matching M-VAVE OTA/UBOOT commands (`F0 22 24 35 ... F7`, including `7F` update and `7D` UBOOT).
3. **Own state on the phone:** Never rely on volatile FM-1 flash/RAM for controller mappings (for example, Melodee 1.6.1's MIDI-learn table resets on power-off). Store all Tomo profiles and presets locally on Android.
4. **USB-C MIDI transport:** Use `android.media.midi.MidiManager` (`TRANSPORT_MIDI_BYTE_STREAM`, `TYPE_USB`) — **never** raw `UsbManager` open calls for MIDI/audio — to avoid Android 11+ forced re-permission loops on composite audio-capture devices. Run all MIDI I/O on a single dedicated worker thread with a bounded inbox (insert a discontinuity sentinel on overflow; never splice corrupted partial SysEx frames) and a **200 ms echo-suppression window** for 2–3 byte channel messages.
5. **Audio routing & feedback safety:**
   - Default output explicitly to Fold speakers (`AudioTrack.setPreferredDevice(TYPE_BUILTIN_SPEAKER)`) so duplex firmwares don't silently hijack phone audio.
   - Hard-interlock `Live FM-1 Monitor = OFF` whenever `FM-1 Headphone Return` (Melodee 1.6.1 / Stock V16 / FM1 Open) OR Bluetooth A2DP output is active.
   - Canonical internal audio engine rate is **`48,000 Hz` stereo float32**, with automatic resampling from `44.1 kHz` USB inputs and imported files.
   - **Zero heap allocations** inside `TomoAudioEngine.renderBlock()`.
6. **Pure Kotlin core:** `:core:midi`, `:core:profiles`, and `:core:audio` must have **zero Android framework imports** so they run fast deterministic JVM unit tests.
7. **Offline-only v1:** No `INTERNET` permission, no cloud sync, no accounts, no telemetry.

## Multi-Agent Git Workflow

1. **Sync first:** Before starting any task:
   ```bash
   git fetch origin && git checkout main && git pull --rebase origin main
   ```
2. **Branch naming:** Always work on a namespaced feature branch:
   - Antigravity: `antigravity/<topic>`
   - Claude Duet: `claude/<topic>`
   Never force-push `main`.
3. **Pull requests:** Open a PR targeting `main` with a concise summary and exact verification output (test command + result).
4. **Coordinate via `docs/COLLAB_STATUS.md`:** Check who owns which module/task before editing, update status when claiming or finishing work, and leave a brief handoff log entry.
5. **Small, focused commits:** Keep PRs cleanly scoped to one module or vertical slice so reviews stay fast and merge conflicts stay rare.
