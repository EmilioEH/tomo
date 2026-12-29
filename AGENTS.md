# AGENTS.md — Shared Instructions for Tomo

These rules apply to **all coding agents** working in `EmilioEH/tomo` (Antigravity, Claude Duet, and others).

## Current Gate (STOP Before Scaffolding)

**Do NOT scaffold Android/Gradle code, add dependencies, or create app modules yet.**
Emilio has locked the v1 scope (see [`docs/COLLAB_STATUS.md`](docs/COLLAB_STATUS.md)). Claude Duet's [spec review](docs/reviews/2026-12-29-claude-duet-spec-review.md) is worked into [`docs/specs/2026-12-29-tomo-design.md`](docs/specs/2026-12-29-tomo-design.md). Once Emilio approves the updated spec, the next step is the shared implementation plan, and only then scaffolding. Docs, review feedback, and research refinements are welcome now.

## Hardware & Platform Safety Invariants

1. **User's FM-1 hardware:** Newer **UC25HQ80** SPI NOR flash (**JEDEC `0xB36014`, 1 MiB**), distinct from earlier Puya `P25Q80` (`0x856014`). Stock backup is official V15 (`FM-1_015`).
2. **NO firmware flashing / OTA SysEx ever:** Tomo is a live companion, never a flasher. Enforce an outbound SysEx **allowlist** in `:core:midi`: only the exact messages listed in the design spec, Section 3, may go out, and everything else is dropped. That keeps out M-VAVE OTA/UBOOT commands (`F0 22 24 35 ... F7`, including `7F` update and `7D` UBOOT) and the editor commands (`F0 7D 46 4C ...`) that can erase samples and presets. Adding a message needs its own reviewed PR.
3. **Own state on the phone:** Never rely on volatile FM-1 flash/RAM for controller mappings (for example, Melodee 1.6.1's MIDI-learn table resets on power-off). Store all Tomo profiles and presets locally on Android.
4. **USB-C MIDI transport:** Use `android.media.midi.MidiManager` (`TRANSPORT_MIDI_BYTE_STREAM`, `TYPE_USB`) — **never** raw `UsbManager` open calls for MIDI/audio — to avoid Android 11+ forced re-permission loops on composite audio-capture devices. Run all MIDI I/O on a single dedicated worker thread with a bounded inbox (insert a discontinuity sentinel on overflow; never splice corrupted partial SysEx frames) and a **200 ms echo-suppression window** for 2–3 byte channel messages. FoMni-1 answers with different notes from the ones it was sent, so it needs the wider per-channel rule in the design spec, Section 3.
5. **Audio routing & feedback safety:**
   - Default output explicitly to the Fold speakers so duplex firmwares don't silently hijack phone audio. `setPreferredDevice()` takes an `AudioDeviceInfo` and is only a request, so check `getRoutedDevice()` too.
   - `Live FM-1 Monitor` starts OFF.
   - Hard-interlock `Live FM-1 Monitor = OFF` whenever `FM-1 Headphone Return` (Melodee 1.6.1 / Stock V16 / FM1 Open) OR Bluetooth A2DP output is active.
   - Canonical internal audio engine rate is **`48,000 Hz` stereo float32**, with automatic resampling from `44.1 kHz` USB inputs and imported files. USB input resampling must **adapt to clock drift** between the FM-1 and the phone.
   - Correct the **recording delay on every route**, not only Bluetooth.
   - Keep loops and samples as 16-bit in direct buffers, off the Java heap.
   - **Zero heap allocations** inside `TomoAudioEngine.renderBlock()`.
6. **Pure Kotlin core:** `:core:midi`, `:core:profiles`, and `:core:audio` must have **zero Android framework imports** so they run fast deterministic JVM unit tests.
7. **Offline-only v1:** No `INTERNET` permission, no cloud sync, no accounts, no telemetry.
8. **Two layouts only:** Unfolded and Cover Screen. The regular Z Fold 8 does not support Flex Mode, so there is no 90° Tabletop layout. The Tabletop view in `docs/mockups/` is retired.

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
