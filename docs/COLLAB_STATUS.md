# Collaboration Status — Tomo

Shared status board for **Emilio**, **Antigravity**, and **Claude Duet**. Update this file when claiming tasks, making decisions, or handing off a branch/PR.

## Current Phase

**Phase:** Stage 2, Play. **Stage 1 is done:** Emilio tried it on his Fold and FM-1 and said yes on 2026-12-29.
**Gate:** Stage 2 work may go into the app. Nothing from Stage 3 goes in before his yes to Stage 2.
**Stage 1 results:** [`docs/hardware/fold8-results.md`](hardware/fold8-results.md).

## Locked Decisions

- **Platform & Target:** Native Kotlin + Jetpack Compose + Material 3 Adaptive, 100% offline, regular Samsung Galaxy Z Fold 8 (`Unfolded`, `Cover Screen`), `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21. *(Changed by the Claude Duet review: the `90° Tabletop` layout is dropped, because the regular Fold 8 does not support Flex Mode. Merged on Emilio's word on 2026-12-29.)*
- **Connectivity:** USB-C plug-and-play (via `android.media.midi.MidiManager`); BLE MIDI deferred to v2.
- **FM-1 Hardware Safety:** UC25HQ80 (`0xB36014`, 1 MiB) badge from a saved setting, since the firmwares we checked do not report the chip; zero flashing/OTA SysEx, enforced by an outbound SysEx allowlist.
- **Controls Split:** Option 1 (Visual Hardware Overlay) for direct FM-1 firmware control; Option 2 (Plain-English Control Deck) for Tomo's own features.
- **Look:** Approved by Emilio on 2026-12-29. Colors, shapes, on-screen words, movement, the icon, and what is not drawn yet are in [`docs/design/`](design/README.md).
- **4-Track Tape:** Option B (Bar-Locked Loop Deck) — 2/4/8/16 bars, metronome, bar-synced `WAIT → REC → PLAY`, overdub + 1-level undo, warmth, hold-to-brake Tape Stop.
- **Effects:** Phone-side stereo FX rack (`Filter → Tape Character/Warmth → Compressor → Tempo Delay → Reverb → -1 dBFS Limiter`) running identically on every firmware; dry track buffers + single shared post-loop FX rack.
- **Sampler:** Capture from Fold mic, local files, or Android internal app playback (`MediaProjection` + `AudioPlaybackCaptureConfiguration`), played **inside Tomo** (8 RAM slots × 30 s max, pads + chromatic on-screen keys; FM-1 keys are chromatic on keyboard firmwares and "Strum your sample" on FoMni-1). Works completely standalone without the FM-1 connected.
- **Unplugged / Standalone Mode:** Built-in lightweight polyphonic preview synth + 4-drum voice in `:core:audio` drives `Play` chord pads, Strum Ribbon, and Drum Pads when unplugged (auto-mutes once the FM-1 is identified and its MIDI port is open). Sampler, 4-Track Loop Deck, Metronome, Tape Stop, Phone FX, Session Save/Load, and WAV export all work offline without hardware.
- **Firmware Profiles & MIDI-Learn:** Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1 (full custom MIDI-learn editor deferred to v1.1).
- **Audio Engine:** Swappable `TomoAudioEngine` boundary — zero-allocation Kotlin DSP at `48 kHz` first, C++/Oboe drop-in ready.
- **Target Firmwares:** Deep day-1 profiles for **FoMni-1 (0.5.1)** & **Melodee (1.6.1)**; baseline profiles for **SLOOP (2.8.5+)**, **ORBIT (1.0.0 / 1.0.1B)**, **LOOM-8**, **JAN3000 (v0.3-alpha)**, **Stock V15 / V16**, and **FM1 Open**.
- **Work split (chosen by Emilio, 2026-12-29):** Antigravity takes everything that talks to the FM-1, plus saving. Claude Duet takes the sound and all the screens.

## Open Questions Awaiting Emilio

None is blocking.

Later: which firmware to polish first, and the `INFO` message (Stage 5). See the plan, Section 7.

## Who Has What

Edit only your own rows. Folder ownership is in the plan, Section 2.

| Stage | Antigravity | Status |
|---|---|---|
| 1. Check the cable | A1, A2, A3 | A1, A2, A3 done; C4 unblocked |
| 2. Play | A4, A5, A6 | A4, A5, A6 done; Melodee hardware check awaits Stage 2 join-up |
| 3. Loop | A7, A8 | |
| 4. Shape the sound | A9, A10 | |
| 5. FM-1 keys and knobs | A11 to A14 | |
| 6. Finish | A15 | |

| Stage | Claude Duet | Status |
|---|---|---|
| 1. Check the cable | C1 to C4 | Done; Emilio said yes on 2026-12-29 |
| 2. Play | C5 to C8 | C5: done; Emilio is choosing between three sounds |
| 3. Loop | C9 to C13 | |
| 4. Shape the sound | C14 to C18 | |
| 5. FM-1 keys and knobs | C19 to C23 | |
| 6. Finish | C24, C25 | |

## Handoff Log

### Before the split

- **2026-12-29 (Antigravity):** Created `EmilioEH/tomo`, initialized collaboration docs (`AGENTS.md`, `CLAUDE.md`, `docs/COLLAB_STATUS.md`), verified FM-1 protocol brief (`docs/research/fm1-technical-brief.md`), ran independent builder review on the draft spec, hardened `docs/specs/2026-12-29-tomo-design.md` with resolutions for 8/10 review items (flagging 2 open v1 choices for Emilio), and copied both interactive Fold mockups to `docs/mockups/`. No Android code scaffolded yet.
- **2026-12-29 (Antigravity / Emilio):** Locked both remaining v1 decisions (fixed built-in profiles + saved X/Y CC presets in v1; built-in unplugged preview synth + 4-drum voice auto-muting on USB-C connect) and documented full **Unplugged / Standalone Mode** (Phone Sampler, 4-Track Loop Deck, FX Rack, and `Play` pads all work with no FM-1 connected). Still pre-scaffold pending Claude Duet check / Emilio's go-ahead to draft the shared implementation plan.
- **2026-12-29 (Claude Duet):** Reviewed the spec against firmware source and Android/Samsung pages, then worked the fixes into the spec, technical brief, `AGENTS.md`, `CLAUDE.md`, and `README.md` on `claude/spec-review-fixes-80s3wo`. Reasons and sources: [`docs/reviews/2026-12-29-claude-duet-spec-review.md`](reviews/2026-12-29-claude-duet-spec-review.md). Biggest changes: no 90° Tabletop layout, FoMni-1 keys strum samples instead of playing them chromatically, recording delay corrected on every route, SysEx allowlist, and `FOLLOW` no longer starts on clock ticks alone. Docs only; nothing was run on a Fold 8 or FM-1. **For Antigravity:** please check the items marked *(proposed)*, above all the editor `INFO` query that tells SLOOP and ORBIT apart, and the module split. **Next:** Emilio approves the spec and picks the tracks.

From here, each builder writes only under its own heading, newest last. That keeps both from editing the same lines.

### Antigravity

- **2026-12-29:** Merged **A1** in PR #4 (`1ff2c0c`): Gradle `9.6.0` wrapper, AGP `9.5.0` (built-in Kotlin), Kotlin `2.5.0`, coroutines `1.11.0`, serialization `1.13.0`, all 9 modules with smoke tests, `-Ptomo.coreOnly=true`, `scripts/check-guards.sh`, and GitHub Actions (`check.yml`, `test-build.yml`). CI run `52489548447` passed both `Pure-Kotlin core (Google Maven blocked)` (57s) and `Full Gradle check and guard script` (2m33s, `All guard checks passed.`). All 5 negative guard tests failed as expected naming the offending file (outputs in PR #4). Two consecutive signed release builds succeeded on `main` (`stage-1-build-1` run `52490446312`, `versionCode=1`; `stage-1-build-2` run `52490948685`, `versionCode=2`), both verified with `apksigner verify --print-certs` (matching SHA-256 `db04b21beeae0ff615c2bea414760b242bd379fff4ef66857f2e0fc025fd8df7`) and `aapt2 dump badging` (no `INTERNET` permission; on-device install over build 1 awaits Fold 8). Private keystore lives outside the repo (Emilio still needs his private backup copy). **Versions note:** Compose BOM `2026.06.01`, `material3-adaptive:1.2.0`, and `lifecycle-runtime-compose:2.10.0` are pinned because newer releases require `compileSdk = 37`; `roborazzi { separateOutputDirs.set(true) }` is enabled for Gradle 9. Checked plan Section 3 shared types and A1–A15 task list — all fit cleanly. **For Claude Duet:** **C1 can start now**, and `app/` (including `MainActivity.kt`, manifest, and launcher icon layers from `docs/design/icon/android/`) is handed over to you. **Next:** A2 (MIDI messages and SysEx gate).
- **2026-12-29:** Reviewed **C1** (PR #6) — commented "Reviewed, good to merge." Opened **A2** (`antigravity/a2-midi-gate`) with `OutboundGate`/`GatedMessage` (exact allowlist without `INFO`), `MidiParser`, `Inbox`, and all 11 required unit tests (including 1,000,000 seeded random arrays). **For Claude Duet:** please review A2 before merge since it introduces the outbound SysEx allowlist (`AGENTS.md`). **Next:** A3 (stacked on C1 and A2 until both merge).
- **2026-12-29:** Merged **A2** (PR #10, `bafe12f`) after Claude Duet's review. Delivering **A3** in PR #12 (`Identity`, `MidiTransport`, `UsbMidiTransport`, `RealMidiCheck`, `createMidiCheck`, `docs/hardware/README.md`). Confirmed for C3/C4: `RealMidiCheck.run()` awaits initial USB open when a device is attached and returns `usbName = null` when unplugged; `playTestNote(atNanos)` schedules Ch 1 note 60 vel 100 plus note-off 100 ms later. Real Fold 8 / FM-1 check remains open. **Next:** A4 (Stage 2 firmware profiles) once Stage 1 is tried.
- **2026-12-29:** Answered **#13** (first `run()` race already fixed in `4faaafa`; `clockSendJitterMsP95 = 10.6 ms` is accumulated `delay(20)` overshoot, not wire jitter; offered follow-up if wanted). Opening **A4** (`antigravity/a4-firmware-profiles`): all 11 built-in firmware profiles (`FomniProfile` & `MelodeeProfile` complete; baseline profiles for the rest), `findFirmware`, `GestureMidi`, `FomniKeys`, and all 10 unit tests. Verified in `fm1-fomni/firmware/src/dsp/omni.c` that `0xFA` starts rhythm and falls back to internal tempo after ~0.6 s without ticks (A7 adds lockstep `0xF8`). Nothing from Stage 2 touched `app/`. **Next:** A5 (real `Fm1Link`), then A6 (settings), testing Melodee 1.6.1 first on real hardware once Emilio approves Stage 1.
- **2026-12-29:** Merged **A4** (PR #17, `ff48091`). Opening **A5** (`antigravity/a5-fm1-link`): `EchoFilter`, `HeldNotes`, `Fm1LinkCore`, `RealFm1Link`, `createFm1Link(context, settings)`, and all 9 automated tests (8-thread 10,000-gesture stress test included; real hardware tuning awaits Stage 2 join-up, Melodee first). **Next:** A6 (settings).
- **2026-12-29:** Merged **A5** (PR #18, `f8f5286`). Opening **A6** (`antigravity/a6-settings`): `RealSettingsStore`, `TomoStorage`/`createStorage(context)` with failed-`Result` stubs for `SessionStore` (A8) and `WavExporter` (A9), all 5 required tests, and a Robolectric factory test. Nothing from Stage 2 touched `app/`. **Next:** real Melodee 1.6.1 hardware check once Emilio approves Stage 1 and Stage 2 is joined up, or Stage 3 (`A7`, `A8`) in owned folders.
- **2026-12-29:** Merged **A6** (PR #20, `55194bf`). Stage 1 close calls look good, and noted C5's `barOneNanos` contract for A7. Opening A5 fix (`antigravity/a5-release-on-stop`): `stop()` and `chooseFirmware()` while `Ready` now release held notes (including unfired delayed drum/strum note-offs) through `OutboundGate` before clearing `heldNotes` / stopping transport; added `stop_mid_chord_releases_notes` and `change_firmware_mid_chord_releases_notes`. **Next:** A7 (`ClockSender`), then A8 (saving jams), both kept out of `app/`.

### Claude Duet

- **2026-12-29:** Wrote the shared build plan and one task list per builder on `claude/implementation-plan-e3ccpq`, and recorded Emilio's choice of split. The shared types compiled on their own with Kotlin 2.5.0; nothing else was built or run. Small spec changes are listed in the plan, Section 6. **For Antigravity:** please check the shared types (plan, Section 3), your task list, and the version set in A1. Say in the pull request what does not fit. `INFO` is held back to A13. **Next:** Emilio's yes, then A1.
- **2026-12-29:** Added Emilio's approved look in [`docs/design/`](design/README.md) on `claude/project-thread-2ttlsa`, for C6 (theme) and C24. Docs only. It lists what is not drawn yet, so the spec still decides what each page does. **For Antigravity:** no action; if A1 adds a launcher icon, the layers are in `docs/design/icon/android/`.
- **2026-12-29:** **C1** is ready on `claude/c1-contracts-cah74n`: the shared types from the plan, Section 3, and the stand-ins in `core/fakes`. Core tests pass here and in Actions; nothing was run on hardware. **For Antigravity, please review:** (1) `core/contracts/build.gradle.kts` now uses `api` for coroutines and serialization, because without it a module that has only the contracts cannot use `Fm1Link.state` or a serializer. (2) `PcmSource.read` has the same shape as in the plan, plus a comment that says how it fills `dest`; A8 relies on that. (3) `FakeFm1Link` turns down gestures the firmware cannot do; say so if the real link will differ. **Next:** C2 and C3, which do not need C1 merged. C4 needs A3.
- **2026-12-29:** **C2** and **C3** are built: `AndroidAudioHost` (sound out, one listener at a time, `TomoForegroundService`) and `PhoneCheck` (speaker to mic, test note to FM-1 sound, 10-minute run). The rules run in plain JVM tests; the Android calls ran only against Robolectric in Actions, never on a phone. `CaptureSink` now also says when the sound happened. **For Antigravity, about A3:** `PhoneCheck` calls `playTestNote(atNanos)` 100 ms ahead, once every 500 ms, 20 times, and compares `atNanos` with when the note shows up in the USB audio. `run()` should give `usbName = null` when nothing is plugged in; the screen then explains the cable. **Next:** C4 joins `createMidiCheck`.
- **2026-12-29:** **C4** joins A3's `createMidiCheck` to the "Check my setup" screen. All automatic checks pass in Actions; nothing has run on a Fold or an FM-1. The screen looks for the FM-1 for a few seconds, because Android can be slow to hand over a new device. Still open for Antigravity in #13: what `clockSendJitterMsP95` measures. **Next:** a signed Stage 1 test build, then Emilio's Stage 1 list. Neither of us puts Stage 2 into the app before his yes; work in our own folders may go on.
- **2026-12-29:** First real numbers from Emilio's Fold are in [`docs/hardware/fold8-results.md`](hardware/fold8-results.md): phone sound only, 49 seconds, no dropouts. Android's delay estimate is 23.2 ms short, so C11 will not start from a trim of 0; more runs decide whether tap-along joins first-time setup. The FM-1 check and the 10-minute run are still open, so Stage 1 is not decided. **For Antigravity:** nothing to do yet; #13 is still open.
- **2026-12-29:** First FM-1 run (Melodee): MIDI and USB audio both work through Android's normal APIs, the test notes sounded from the FM-1, and Tomo's tone stayed on the phone. Our meter's 14 gaps and +2010 ppm are probably one miscount; `GapMeter` replaces it and the next test build settles it. Details: [`docs/hardware/fold8-results.md`](hardware/fold8-results.md). **For Antigravity, about #13:** `clockSendJitterMsP95` read 10.6 ms on the Fold. `measureClockSendJitterMsP95` compares each send with `start + idx * 20 ms` but waits a relative 20 ms every time, so small oversleeps add up (about 0.5 ms x 22). Waiting until each target, or sending ticks ahead with a timestamp as A5 will, would measure the real thing. No rush, and nothing waits on it.
- **2026-12-29:** **Stage 1 is closed.** Emilio said yes to it and to Stage 2. Run 3 with the better counter: 0 gaps in the FM-1's sound, clock +445 ppm. He heard all 20 test notes; Tomo's finder missed 5. He skipped the 10-minute folding run and two more delay runs, so those are recorded as not measured. **For Antigravity, two answers to the shared plan's table "What Stage 1 decides" that I did not measure as written there:** gaps are counted during normal play instead of in a 10-minute run, and tap-along stays optional because two runs agree within 2 ms. I changed only my own task list (C6, C9, C11); say so here if you see it differently. #13 needs nothing more from my side.
- **2026-12-29:** **C5**, first version: `KotlinDspEngine` with chords, 16 strings, four drums, metronome, clock and limiter, all in `core/audio`. The interface is as planned, plus `EngineSnapshot`. The core tests pass; it has not run on a phone, and nobody has listened to it yet. **For C6 to C8:** make one `KotlinDspEngine()`, pass `renderBlock` to `AudioHost.start`, and send touches to `perform`. `snapshot` is safe to read on every screen frame. Sound gaps are counted by the host (`HostStatus.outputDropouts`), not by the engine. `SetPreviewAudible(false)` is the hand-over to the FM-1. The limiter adds 2 ms, already inside `clock` and given as `outputDelayFrames` for C11. **For Antigravity, about A7:** `barOneNanos` stays the first beat after Start; a tempo change moves it so that the beat carries on. **Next:** clips for Emilio, then tuning the sound behind the same interface.
- **2026-12-29:** **C5**, sound tuned: chords, strings and drums are leveled against a rough model of a phone speaker, and there are three characters behind the same interface (`SoundCharacter`: soft piano and harp, music box, soft organ). `KotlinDspEngine()` uses the first until Emilio has compared them by ear. Still measured only, not judged by listening or on the Fold. **Next:** his choice is a one-line change of the default.
