# Tomo — Design Specification (v1)

> **Status:** **Approved by Emilio** (all v1 scope choices locked; awaiting final go-ahead / Claude Duet check before implementation plan & scaffold). No Android/Gradle code has been scaffolded yet.
> **Shared Repository:** [`EmilioEH/tomo`](https://github.com/EmilioEH/tomo) (`/home/antigravity/EmilioEH/tomo`)
> **Target Device:** Samsung Galaxy Z Fold 8 (Android 14+, fold-first UI) paired via USB-C to an **M-VAVE FM-1** pocket synthesizer (UC25HQ80 flash, JEDEC `0xB36014`, 1 MiB; stock backup `FM-1_015`).
> **Protocol Reference:** [`docs/research/fm1-technical-brief.md`](../research/fm1-technical-brief.md)

---

## 1. Intent & Why

**Tomo** (Japanese for "companion" / "friend") is a **100% offline, live Android playing companion** for the M-VAVE FM-1 pocket synthesizer. It is designed for a musician with limited synth/keyboard experience who also jams with a **3-year-old**.

When you plug the FM-1 into a Galaxy Z Fold 8 over a single USB-C cable, it should **just work** and solve four core frustrations:
1. **Hidden, remapped controls:** Custom firmwares repurpose the FM-1's physical knobs and buttons without changing printed silkscreen labels. Tomo relabels the hardware live so controls are immediately obvious.
2. **High friction to start playing:** Tomo provides big, mistake-proof touch surfaces ("instant tap and music happens") that stay in key for solo jamming or toddler co-play.
3. **No bar-locked multi-track tape inside minimal firmwares:** Tomo adds a tactile 4-track bar-locked cassette loop deck with metronome, warmth/wobble, and hold-to-brake Tape Stop right on the phone.
4. **Limited onboard effects & sampling:** Tomo runs a real-time phone-side FX rack (compression, tempo-synced delay, reverb, filter, tape character) over the 4-track loop bus, live FM-1 audio (when monitored), and an integrated phone sampler (mic, local files, and capturable app audio played inside Tomo).

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals (v1)
- **Plug-and-play USB-C connection** via Android's MIDI and Audio APIs with zero manual setup; auto-detects loaded firmware and displays a passive UC25HQ80 flash-safety badge.
- **Hybrid control model (user-decided):**
  - **Option 1 — Visual Hardware Overlay** for direct control/decoding of the FM-1's actual firmware (physical faceplate mirror).
  - **Option 2 — Plain-English Control Deck** for Tomo's own features (Instant Tap-to-Play, 4-Track Loop Deck, Phone FX Rack, Phone Sampler).
- **4-Track Bar-Locked Loop Deck (Option B, user-decided):** 2/4/8/16-bar synced cassette pads with metronome, count-in punch-in (`WAIT → REC → PLAY`), overdub + 1-level undo, mute/unmute, warmth, and hold-to-brake Tape Stop.
- **Phone-side FX Rack:** Real-time stereo effects running identically on every firmware (including FoMni-1).
- **Built-in Phone Sampler (played inside Tomo, user-decided):** Capture from Fold mic, local audio files/voice memos, or internal app playback audio (where Android allows); trim and play from pads or chromatically across the FM-1's physical keys over USB MIDI.
- **Fold-first adaptive UI:** Dedicated layouts for **Unfolded**, **90° Tabletop**, and **Cover Screen**, retaining live MIDI/audio state seamlessly across fold/unfold transitions.
- **Deep day-1 firmware profiles:** **FoMni-1 (0.5.1)** and **Melodee (1.6.1)**, plus baseline profiles for **SLOOP (2.8.5+)**, **ORBIT (1.0.0 / 1.0.1B)**, **LOOM-8**, **JAN3000 (v0.3-alpha)**, **Stock V15 / V16**, and **FM1 Open**.
- **Family-friendly safety & persistence *(our call)*:** 1-tap **Kid Lock** mode (2-second hold to exit/delete) and offline session save/load + stereo WAV mix export.

### Non-Goals (v1)
- **No firmware flashing, OTA, or ROM recovery:** Tomo is *never* a flasher clone and strictly blocks emitting M-VAVE OTA/UBOOT SysEx (`F0 22 24 35 ... F7`).
- **No uploading samples into FM-1 hardware flash:** All captured samples live and play inside Tomo.
- **No BLE MIDI in v1:** USB-C is the sole v1 transport (transport interface stays BLE-ready for v2).
- **No cloud, accounts, telemetry, or `INTERNET` permission.**
- **No linear multi-track DAW timeline / piano roll / MIDI clip editor.**

### Anti-Goals (Failure even if it technically runs)
- **Dropping USB MIDI or glitching audio** when folding/unfolding the Z Fold 8 or backgrounding briefly.
- **Silent phone speaker hijack** when plugging in duplex USB audio firmwares without opting into headphone return.
- **Dense synth jargon** on Tomo's `Play`, `Tape`, or `FX & Sample` screens.
- **Accidental destructive taps** (clearing a recorded loop or exiting play mode) during toddler co-play.

---

## 3. Hardware, Firmware & Platform Constraints

Full wire-format tables, exact CC ceilings, Screen Reader SysEx bytes, and per-firmware quirks live in [`docs/research/fm1-technical-brief.md`](../research/fm1-technical-brief.md). Key invariants:

- **SDK & Device:** Galaxy Z Fold 8, `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21, Kotlin, Jetpack Compose, Material 3 Adaptive (`WindowSizeClass` + `collectFoldingFeaturesAsState()`), Jetpack WindowManager.
- **Permissions:** `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, optional `POST_NOTIFICATIONS`. No `INTERNET`.
- **USB-C MIDI Transport:** `android.media.midi.MidiManager` (`TRANSPORT_MIDI_BYTE_STREAM`, `TYPE_USB`) + `DeviceCallback` — never raw `UsbManager` open calls. Single-thread MIDI worker, bounded inbox with discontinuity sentinel on overflow, 200 ms echo suppression, deduplicated X/Y CCs with firmware ceiling scaling, outbound `F0 22 24 35 ... F7` safety blocker.
- **Identity & Flash Badge:** Read-only `0x11` query (`F0 00 32 45 00 00 00 40 7F F7`), passive inspection of unpacked bytes `24..26` for JEDEC ID (`0xB36014` UC25HQ80 vs `0x856014` Puya P25Q80), USB product-name disambiguation for shared `FM-1_900` family, plus manual override pill. All profiles live on-phone (Melodee 1.6.1 MIDI-learn is RAM-only).
- **Audio Routing & Duplex Return *(hardened — Builder Check #5 & #10)*:**
  - Default output explicitly pinned to Fold speakers (`AudioTrack.setPreferredDevice(TYPE_BUILTIN_SPEAKER)`), input pinned to `TYPE_USB_DEVICE`.
  - **FM-1 Headphone Return** is offered on **all duplex firmwares** (`Melodee 1.6.1`, `Stock V16`, `FM1 Open`). When active, it sends **Tomo-generated audio only** (4 tape loops + Phone Sampler + Metronome + Master FX on those loops) to FM-1 USB playback and **hard-interlocks `Live FM-1 Monitor = OFF`** to prevent comb-filtering and Stock V16 USB Loopback howling. *(Our call.)*
  - **Bluetooth A2DP output** is playback-only in v1: auto-disables `Live FM-1 Monitor`, shows a non-blocking recording-latency warning, and provides a simple manual recording-offset slider (`0–80 ms`) in Settings. *(Our call.)*
- **Single-Owner Capture Handoff *(hardened — Builder Check #4)*:**
  - `AudioCaptureManager` enforces **one active capture owner** (`USB_FM1 | FOLD_MIC | APP_PLAYBACK | IDLE`). Entering Fold Mic or App Playback sampling cleanly pauses FM-1 USB capture (and mutes speaker monitoring during Mic sampling by default, with an opt-in headphone-monitor toggle), then resumes USB capture automatically on exit. *(Our call.)*
  - Internal app playback uses `MediaProjection` + `AudioPlaybackCaptureConfiguration` (`USAGE_MEDIA`), starting `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION` after consent and before `getMediaProjection()`, single-use token, with a clear message if a DRM app outputs silence.
- **Foreground Service & Continuity:** `TomoForegroundService` retains active audio/MIDI/capture sessions across fold/unfold, brief app switching, and short screen-off moments.

---

## 4. Approaches Considered & Chosen Architecture

| Approach | Summary | Pros | Trade-offs |
|---|---|---|---|
| **1. Pure Kotlin Audio Engine** | `AudioRecord` + low-latency `AudioTrack`, pre-allocated float buffers | Zero C++/NDK setup; fast builds; easy JVM tests | ~25–40 ms live round-trip; more sensitive to JVM jitter |
| **2. Hybrid Kotlin + C++/Oboe from Day 1** | NDK + CMake + JNI + AAudio/Oboe real-time render loop | Lowest latency (~12–20 ms); zero GC pauses | Heavy upfront NDK/JNI setup; slower first APK |
| **3. Swappable `TomoAudioEngine` — Kotlin DSP First, C++/Oboe Drop-In Ready *(Chosen)*** | Strict `TomoAudioEngine` boundary; ship v1 with zero-allocation Kotlin DSP | Fast, testable APK using preinstalled SDK; clean seam to swap *only* the audio backend to C++/Oboe if Fold 8 testing warrants lower latency | Slightly higher initial live monitor latency (~25–40 ms) until/if C++ backend is swapped in |

### Signal Graph & `TomoAudioEngine` Contract *(hardened — Builder Check #2)*
- **Canonical rate:** `48,000 Hz` stereo interleaved float32 (`blockSize` configurable: `128`/`256` frames), with automatic linear/Hermite input resampling from `44.1 kHz` USB inputs and imported audio files.
- **DRY loops + single shared post-loop FX bus:**
  - The 4 tape track buffers record **DRY** (raw FM-1 USB input and/or raw Sampler output) so overdubbing and undo never stack double reverb/delay, and saved per-track WAVs stay cleanly dry for remixing.
  - Summed track outputs (+ Sampler + live FM-1 monitor when `ON`) feed **ONE shared Master FX Rack**:
    `Filter (SVF LP/HP) → Tape Character/Warmth (single shared processor!) → Compressor → Tempo-Synced Stereo Delay → Stereo Reverb → -1 dBFS Brickwall Safety Limiter`.
  - The **Tape Warmth** slider on `Tape` and **Tape Character** knob on `FX & Sample` are two views of the **exact same single processor** — never two stages in series. *(Our call.)*
  - Metronome clicks bypass the Master FX Rack so clicks stay crisp and dry.
- **Thread-safety & testability:** Lock-free ring buffers / atomic snapshots between UI/MIDI and audio thread; **zero heap allocations** inside `renderBlock()`. Deterministically testable on the JVM with no Android dependencies.

---

## 5. Product & UX Specification

### Persistent Shell & Fold-First Adaptation
- **Top Status Bar (hidden in Kid Lock):** USB-C firmware pill + UC25HQ80 flash badge (tap for device info / offline firmware override), live chord readout, Tempo pill (`BPM`, Tap Tempo, `INT` / `FOLLOW`, Metronome toggle + 4 beat dots), Output/Monitor toggle (`Fold Speakers`, `Live Monitor ON/OFF`, `FM-1 Return` on duplex firmwares), global **FM-1 Keys → Sampler** toggle badge, and **1-tap Kid Lock** icon.
- **4 Workspaces:** `Play`, `Tape`, `FX & Sample`, `FM-1`.
- **Z Fold 8 Postures:**
  - **Unfolded (Expanded):** Slim left rail + dual-pane layouts (`Play` beside mini `Tape` strip; `FX` beside `Sampler`; full faceplate on `FM-1`).
  - **90° Tabletop (Flex Mode):** `FoldingFeature` hinge split — upper half displays status, live chord/beat visual, loop progress, or relabeled FM-1 knobs/screen; lower half lays flat with big tactile pads, Strum Ribbon, transport, and Tape Stop.
  - **Cover Screen (Compact):** Single-pane vertical thumb-friendly stack + bottom nav (no cramped 27-key micro-buttons).

### Kid Lock Mode *(our call)*
- 1 tap enters Kid Lock: hides navigation, Clear/Delete, FX, and settings; fills the screen with high-contrast, color-coded Chords + Strum Ribbon (or Scale/Sample pads) and gentle beat-synced visuals.
- Exit requires a **2-second continuous hold** on a subtle corner unlock button.

### Workspace 1: `FM-1` — Visual Hardware Overlay (Option 1, user-decided)
- Schematic mirroring the physical FM-1 faceplate:
  - **Mini TFT Readout** (active firmware, page, chord/scene, live MIDI TX/RX ticker, `SysEx Sync` vs `CC Direct`).
  - **4 Top Encoders (`SELECT`, `ALGO`, `PRESETS`, `MASTER`)** showing faint printed label + bold firmware role (`MASTER` highlights USB-audio warning on FoMni-1).
  - **Page Buttons (`HOME`, `SEQ`, `FX`, `SEL`, `GLO`)** switching `KN1–KN4` banks (mirrored live via `announce.c` SysEx on FoMni-1 & LOOM-8).
  - **4 Rotary Dials (`KN1–KN4`)** — draggable MIDI CC controls on CC-capable firmwares; labeled `HW Knob · Live Sync` on FoMni-1.
  - **Remapped Function Strip (`ENV`, `LFO`, `ARP`, `PLAY`, `REC`, `OCT−/+`)** showing silkscreen + active role.
  - **27-Key Silicone Keyboard Map** (collapses cleanly to 4 quick pads + decoder cards on Cover Screen).

### Workspace 2: `Play` — Plain-English Instant Tap-to-Play (Option 2, user-decided)
- **FoMni-1:** Big chord buttons (`F, C, G, Dm, Am, Em, G7, Bb` + `Minor`, `+7th`, `Hold`) sending Ch 2 chord voicings + wide multi-touch **16-zone Touch Strum Ribbon** (Ch 1 notes) + Rhythm Play/Stop.
- **Melodee / SLOOP / ORBIT / JAN3000 / FM1 Open:** Scale-locked chord/melody pads (key + scale picker, default C Major) + 4 Drum pads (Ch 10: `36, 38, 42, 39`).
- **LOOM-8:** 12 momentary/latching Throw pads (Ch 11 Notes `72–95`) + 8 Scene launcher pills (Ch 11 `PC 0–7`).
- **Stock V16:** Scale pads + optional **LED Key Guide** toggle (silent Notes `0–26` on `Effect Ch`).
- **Quick Sampler Strip:** Bottom row triggers loaded Tomo sample slots (`S1–S4`, expandable to `S1–S8`).

### Workspace 3: `Tape` — 4-Track Bar-Locked Loop Deck (Option B, user-decided)
- **Master Loop Header:** `2 / 4 / 8 / 16` bars, segmented bar/beat progress bar, and **Clock Mode**:
  - `INT` *(default, our call)*: Tomo runs master clock (60–200 BPM), metronome, and sends MIDI Clock + Start/Stop out.
  - `FOLLOW` *(hardened — Builder Check #7)*: MIDI `Start (0xFA)` anchors Bar 1 Beat 1; if turned on mid-song (ticks `0xF8` without `0xFA`), Tomo begins counting 4/4 immediately and displays a **1-tap `Sync Bar 1`** downbeat re-anchor button. *(Our call.)*
- **4 Large Cassette Loop Pads:**
  - `EMPTY` → tap arms `WAIT (Next Bar 1)` → auto-records on next Bar 1 wrap → auto-loops on loop-length wrap (or immediately on second tap). Tap `PLAYING` to toggle `MUTED`.
  - Secondary controls (hidden in Kid Lock): Overdub toggle + 1-level Undo snapshot, Track Volume, Loop Length Multiplier, Record Source (`FM-1 + Sampler`, `FM-1 Only`, `Sampler Only`), Guarded Clear.
- **BPM Changes, Loop Resizing & `Tape Stop` *(hardened — Builder Check #3)*:**
  - **BPM changes / `FOLLOW` drift:** True cassette **Varispeed** (proportional speed + pitch shift via cubic interpolation — no heavy time-stretcher).
  - **Master loop resize:** Growing (`4 → 8` bars) auto-tiles shorter tracks cleanly; shrinking (`8 → 4` bars) plays the first 4 bars non-destructively without erasing the tail.
  - **`Tape Stop`:** Momentary hold brakes **only the 4-track tape loop bus** (`1.0× → 0.0×` over ~450 ms, springs back up on release) while **keeping master/MIDI clock running steadily underneath** (muting metronome clicks during brake) so connected FM-1 sequencers stay locked on release. *(Our call.)*
- **Shared Warmth Slider:** Bound 1:1 to the Master FX Rack's Tape Character processor.

### Workspace 4: `FX & Sample` — Plain-English FX Rack & Phone Sampler (Option 2)
- **Master FX Rack:** Filter (SVF LP/HP + Res), Tape Character/Warmth (shared with `Tape`), Compressor + `-1 dBFS` brickwall limiter, Tempo-Synced Stereo Delay (`1/8, 1/8D, 1/4, 1/4D, 1/2`), Stereo Reverb, 5 Vibe Presets (`Clean`, `Warm Cassette`, `Dreamy Harp`, `Dub Echo`, `Lo-Fi Toy`), plus touch X/Y pad (Phone FX or FM-1 CC).
- **Built-in Phone Sampler (8 RAM slots × 30 s cap at 48 kHz — *our call*):**
  - 3 sources (single-owner handoff): Fold Mic, Local Audio File (SAF + `MediaCodec`), Internal App Playback (`MediaProjection` + `AudioPlaybackCaptureConfiguration`).
  - Waveform Start/End trim, One-Shot / Loop / Gate modes, Reverse, Normalize.
  - **Play Modes:** 8 Touch Pads **OR** **Chromatic Keyboard Mode** (polyphonic up to 6 voices).
  - **FM-1 Keys → Sampler Routing *(hardened — Builder Check #6)*:** Enabled via an explicit global toggle badge (stays armed while switching to `Tape` to record; 1-tap to disarm). Defaults to **Ch 1 only** on FoMni-1 (avoiding Ch 2/3/10 chord/bass/drum chaos) and **Ch 1** (configurable `1–16`) elsewhere. While armed, auto-switches Tape record source to `Sampler Only` (muting live FM-1 USB audio in Tomo) and shows a 1-line Local-Off / speaker-mute tip. *(Our call.)*

### Offline Sessions & WAV Export *(our call)*
- Save/load sessions locally (`filesDir/sessions/<id>/`: atomic `session.json` + 4 dry track WAVs + sample slot WAVs).
- 1-tap stereo mix export (wet through Master FX Rack) to `Music/Tomo/` via `MediaStore` as 16-bit 48 kHz `.wav` + Android Share Sheet.

### Unplugged / Standalone Mode *(confirmed by Emilio)*
Without the FM-1 connected, **Tomo works fully standalone**:
- **Phone Sampler:** Record from Fold mic, import audio files/voice memos, or capture capturable app audio; play from the 8 touch pads OR on-screen chromatic keyboard.
- **`Play` Pads:** Driven by a lightweight built-in polyphonic preview synth (warm electric-piano/harp) + 4-drum voice in `:core:audio` so Chord Pads, Strum Ribbon, and Drum Pads make music offline anywhere — and **auto-mute the instant an FM-1 connects over USB-C**.
- **4-Track Loop Deck + Metronome + Tape Stop + Phone FX Rack:** Record and layer the Sampler and Preview Synth onto Tracks 1–4, apply Compression/Delay/Reverb/Filter/Warmth, save sessions, and export WAVs.

Plugging in the FM-1 over USB-C seamlessly hands `Play` over to FM-1 MIDI, enables USB FM-1 audio capture + Hardware Overlay (`FM-1`), and lets the FM-1's physical 27 keys play Tomo's samples chromatically.

---

## 6. Module Architecture & Data Flow

```mermaid
flowchart LR
    subgraph Hardware ["Hardware & Phone Inputs"]
        FM1M["FM-1 USB-C MIDI / SysEx"]
        FM1A["FM-1 UAC1 Audio (44.1 / 48 kHz)"]
        MIC["Fold Mic / Audio Files / App Playback"]
    end

    subgraph Data [":data:android"]
        MIDI["UsbMidiTransport\n(MidiManager + Worker + Safety Filter)"]
        CAP["AudioCaptureManager\n(Single-Owner Handoff: USB | Mic | App)"]
        OUT["AndroidAudioHost\n(Speaker Default / Duplex Return)"]
        STORE["SessionStore & WavExporter\n(Atomic filesDir + MediaStore)"]
        SVC["TomoForegroundService"]
    end

    subgraph Core [":core:* (Pure Kotlin JVM)"]
        PROTO[":core:midi\nParser, Clock, ChordDetector,\n0x11/JEDEC, announce.c SysEx"]
        PROF[":core:profiles\nFoMni1, Melodee16, Sloop, Orbit,\nLoom8, Jan3000, V15/V16, Open"]
        DSP[":core:audio\nTomoAudioEngine (48 kHz),\nDRY 4-Track Looper, 8-Slot Sampler,\nShared Post-Loop FX Rack, Tape Stop"]
    end

    subgraph UI [":app (Jetpack Compose + M3 Adaptive)"]
        FOLD["Fold-First UI\nUnfolded | 90° Tabletop | Cover Screen\nPlay · Tape · FX & Sample · FM-1 · Kid Lock"]
    end

    FM1M <--> MIDI
    FM1A --> CAP
    MIC --> CAP
    MIDI <--> PROTO
    PROTO <--> PROF
    CAP --> DSP
    PROTO --> DSP
    DSP --> OUT
    DSP <--> STORE
    PROTO <--> FOLD
    PROF --> FOLD
    DSP <--> FOLD
    SVC -. keeps alive .-> MIDI
    SVC -. keeps alive .-> DSP
```

- **`:core:midi`** *(pure Kotlin JVM)* — Streaming parser, bounded discontinuity inbox, 200 ms echo suppressor, outbound `F0 22 24 35 ... F7` blocker, MIDI Clock + `FOLLOW` phase tracker with `Sync Bar 1`, chord detector, `0x11`/JEDEC parser, `F0 7D 53 52` Screen Reader client.
- **`:core:profiles`** *(pure Kotlin JVM)* — Declarative `FirmwareProfile` definitions matching `docs/research/fm1-technical-brief.md` exactly.
- **`:core:audio`** *(pure Kotlin JVM)* — `TomoAudioEngine` interface, lock-free command queue, zero-allocation `KotlinDspEngine` (48 kHz stereo float32), Hermite/cubic resampler, dry 4-track varispeed looper with 1-level undo & loop-bus Tape Stop, 8-slot 6-voice sampler, lightweight unplugged preview synth + 4-drum voice (auto-mutes on FM-1 USB-C connect), and single shared post-loop FX rack (incl. `-1 dBFS` limiter).
- **`:data:android`** *(Android library)* — `UsbMidiTransport`, `UsbAudioDeviceFinder` (incl. LOOM-8 >2-ch warning), single-owner `AudioCaptureManager`, `PlaybackCaptureBridge`, `FileSampleDecoder`, `AndroidAudioHost`, `SessionStore`/`WavExporter`, `TomoForegroundService`.
- **`:app`** *(Android app)* — Single-activity Compose UI + Material 3 Adaptive, `TomoViewModel`, Kid Lock, 4 workspaces.

---

## 7. Locked v1 Scope Decisions *(confirmed by Emilio)*

Everything raised by the independent builder review is now resolved:

1. **Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1** (full user custom MIDI-learn editor deferred to v1.1).
2. **Built-in lightweight preview synth + 4-drum voice in `:core:audio`** so `Play` chord pads, the Strum Ribbon, and standalone Sampling/Looping all work offline with no FM-1 connected (auto-mutes on USB-C FM-1 connect).

---

## 8. Minor Calls Made for You to Check

All of these are **our calls** — easy to adjust before scaffolding:
- **Dry loop tracks + one shared post-loop FX bus** (single Tape Warmth/Character processor; dry saved track WAVs; wet exported mixes).
- **Varispeed tape response** on BPM changes + non-destructive loop resizing + `Tape Stop` braking only the 4-track loop bus while keeping master/MIDI clock locked.
- **Single-owner capture handoff** (pausing USB FM-1 capture cleanly while recording Mic or App Playback).
- **`FM-1 Headphone Return`** on all 3 duplex firmwares (`Melodee 1.6.1`, `Stock V16`, `FM1 Open`), sending Tomo-only audio and hard-interlocking `Live Monitor = OFF`.
- **Global `FM-1 Keys → Sampler` toggle** defaulting to Ch 1 only (auto-sets Tape source to `Sampler Only` while armed).
- **`FOLLOW` mode** anchors on `0xFA`, counts 4/4 immediately on mid-song `0xF8`, with a 1-tap `Sync Bar 1` button.
- **Bluetooth A2DP** treated as playback-only (auto-disables Live Monitor + manual `0–80 ms` offset slider).
- **48 kHz internal rate**, **8 RAM sample slots × 30 s cap**, **1-tap Kid Lock**, **Offline Sessions + WAV Export**, and repo path `/home/antigravity/EmilioEH/tomo`.

---

## 9. What's Left to the Builder

- Exact Gradle version catalog (`libs.versions.toml`), Compose BOM, Material 3 Adaptive, WindowManager, Coroutines/Serialization versions targeting SDK 35/36 & Java 21.
- Material 3 visual theme tokens, typography, icons, and gentle beat-pulse animations.
- Exact DSP filter coefficients, reverb topology, compressor attack/release curves, and wow/flutter math (meeting zero-allocation, no NaN/Inf, `-1 dBFS` limiter invariants).
- Exact `session.json` schema fields/versioning and JVM unit test suite layout (plus optional integration tests against `joakimeriksson/fm1-emu`).
