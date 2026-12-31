# Tomo — Design Specification (v1)

> **Changed since, on Emilio's word (2026-12-31):** no Tape Stop, and five tabs in one frame: [one frame](../plans/2026-12-31-one-frame.md).

> **Status:** Scope approved by Emilio. The fixes from [Claude Duet's spec review](../reviews/2026-12-29-claude-duet-spec-review.md) were merged on his word on 2026-12-29. The [build plan](../plans/2026-12-29-tomo-build-plan.md) says how it gets built and lists its small changes to this spec (its Section 6). No Android/Gradle code has been scaffolded yet. Items marked *(proposed)* are engineering judgment, open to change by either agent or Emilio.
> **Shared Repository:** [`EmilioEH/tomo`](https://github.com/EmilioEH/tomo) (`/home/antigravity/EmilioEH/tomo`)
> **Target Device:** Samsung Galaxy Z Fold 8, the regular model and not the Ultra (5.5" cover, 7.6" inner; ships with Android 17; app `minSdk` is Android 14), paired via USB-C to an **M-VAVE FM-1** pocket synthesizer (UC25HQ80 flash, JEDEC `0xB36014`, 1 MiB; stock backup `FM-1_015`).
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
- **Plug-and-play USB-C connection** via Android's MIDI and Audio APIs with zero manual setup; auto-detects loaded firmware (asking once when several firmwares look the same) and shows a UC25HQ80 flash badge from a saved setting.
- **Hybrid control model (user-decided):**
  - **Option 1 — Visual Hardware Overlay** for direct control/decoding of the FM-1's actual firmware (physical faceplate mirror).
  - **Option 2 — Plain-English Control Deck** for Tomo's own features (Instant Tap-to-Play, 4-Track Loop Deck, Phone FX Rack, Phone Sampler).
- **4-Track Bar-Locked Loop Deck (Option B, user-decided):** 2/4/8/16-bar synced cassette pads with metronome, count-in punch-in (`WAIT → REC → PLAY`), overdub + 1-level undo, mute/unmute, warmth, and hold-to-brake Tape Stop.
- **Phone-side FX Rack:** Real-time stereo effects running identically on every firmware (including FoMni-1).
- **Built-in Phone Sampler (played inside Tomo, user-decided):** Capture from Fold mic, local audio files/voice memos, or internal app playback audio (where Android allows); trim and play from pads, on-screen keys, or the FM-1's physical keys over USB MIDI (chromatic on keyboard firmwares such as Melodee; "Strum your sample" on FoMni-1, whose keys strum chords).
- **Fold-first adaptive UI:** Dedicated layouts for **Unfolded** and **Cover Screen**, retaining live MIDI/audio state seamlessly across fold/unfold transitions.
- **Deep day-1 firmware profiles:** **FoMni-1 (0.5.1)** and **Melodee (1.6.1)**, plus baseline profiles for **SLOOP (2.8.5+)**, **ORBIT (1.0.0 / 1.0.1B)**, **LOOM-8**, **JAN3000 (v0.3-alpha)**, **Stock V15 / V16**, and **FM1 Open**.
- **Family-friendly safety & persistence *(our call)*:** 1-tap **Kid Lock** mode (2-second hold to exit/delete) and offline session save/load + stereo WAV mix export.

### Non-Goals (v1)
- **No firmware flashing, OTA, or ROM recovery:** Tomo is *never* a flasher clone. It can send only the few SysEx messages on its allowlist (Section 3), so M-VAVE OTA/UBOOT SysEx (`F0 22 24 35 ... F7`) and Melodee's editor commands can never go out.
- **No uploading samples into FM-1 hardware flash:** All captured samples live and play inside Tomo.
- **No 90° Tabletop / Flex Mode layout:** the regular Z Fold 8 does not support Flex Mode. Samsung says its hinge is made to be fully open or fully closed ([source](https://www.samsung.com/us/smartphones/galaxy-z-fold8)). *(Optional later: a hands-free loop/beat display on the cover screen.)*
- **No BLE MIDI in v1:** USB-C is the sole v1 transport (transport interface stays BLE-ready for v2).
- **No cloud, accounts, telemetry, or `INTERNET` permission.**
- **No song timeline and no free piano roll.** Each of the four `Groove` parts has one simple step grid, in key, 4 bars at most, and live playing keeps its own timing. *(Changed by Emilio, 2026-12-29. Before: no piano roll or MIDI clip editor of any kind.)*

### Anti-Goals (Failure even if it technically runs)
- **Dropping USB MIDI or glitching audio** when folding/unfolding the Z Fold 8 or backgrounding briefly.
- **Silent phone speaker hijack** when plugging in duplex USB audio firmwares without opting into headphone return.
- **Dense synth jargon** on Tomo's `Play`, `Tape`, or `FX & Sample` screens.
- **Accidental destructive taps** (clearing a recorded loop or exiting play mode) during toddler co-play.

---

## 3. Hardware, Firmware & Platform Constraints

Full wire-format tables, exact CC ceilings, Screen Reader SysEx bytes, and per-firmware quirks live in [`docs/research/fm1-technical-brief.md`](../research/fm1-technical-brief.md). Key invariants:

- **SDK & Device:** Galaxy Z Fold 8, `minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`, Java 21, Kotlin, Jetpack Compose, Material 3 Adaptive (`WindowSizeClass`), Jetpack WindowManager. A brief `HALF_OPENED` report while the phone is being folded keeps the Unfolded layout. Test on Android 17 (what the Fold 8 ships with) as well as 14.
- **Permissions:** `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, optional `POST_NOTIFICATIONS`. No `INTERNET`.
- **USB-C MIDI Transport:** `android.media.midi.MidiManager` (`TRANSPORT_MIDI_BYTE_STREAM`, `TYPE_USB`) + `DeviceCallback` — never raw `UsbManager` open calls. Single-thread MIDI worker, bounded inbox with discontinuity sentinel on overflow, deduplicated X/Y CCs with firmware ceiling scaling. USB MIDI and USB audio can appear at different moments after plugging in, so treat them as two connections.
- **Outbound SysEx Allowlist:** Drop every outgoing SysEx message except these exact ones:

  | Message | Bytes | When |
  |---|---|---|
  | Identity, short | `F0 00 32 45 00 00 00 40 7F F7` | On connect |
  | Identity, full | `F0 00 32 45 08 00 00 40 00 7E 01 F7` | After a short answer that is a name plus three digits |
  | Screen Reader `HELLO` / `BYE` / `WHERE` | `F0 7D 53 52 01 01 F7` / `… 02 00 F7` / `… 03 00 F7` | Only once FoMni-1 or LOOM-8 is identified |
  | Editor `INFO` *(not in the first build; needs Emilio's yes, plan task A13)* | `F0 7D 46 4C 01 F7` | Only after an `FM-1_900` identity, to tell SLOOP, ORBIT and Felucca apart |

  A blocklist is not enough: Melodee's editor commands (`F0 7D 46 4C …`) include ones that erase samples and presets. The filter must also catch a blocked message that arrives in pieces or with a realtime byte in the middle, because the firmware skips realtime bytes and still acts on it. Anything new, such as DX7 banks, needs its own reviewed entry.
- **Echo Suppression:** Drop identical 2–3 byte channel messages that come back within 200 ms. FoMni-1 needs a wider rule: it answers with its *own* string and chord notes, which can differ from what Tomo sent. While FoMni-1 is connected, ignore note-ons on Ch 1 for 200 ms after a ribbon touch and on Ch 2 for 200 ms after a chord press (tune on hardware), and ignore note-offs that match no sounding note.
- **Identity:** Send the short query, then the full one when the table above says so, and allow for no second answer. FoMni-1 0.5.1 answers `FM-1_800`, then `FM-1_8000501`. Check the USB product name first (`FoMni FM-1`, `Melodee FM-1`, `LOOM-8 FM-1`), then the identity. SLOOP and ORBIT share both the name `Felucca` and the identity `FM-1_900`, so without `INFO` Tomo must ask which one it is, then remember the answer. A manual override pill is always there.
- **Flash Badge:** Show "UC25HQ80 (set by you)" from a saved setting. No firmware we checked fills in bytes `24..26` of the identity reply, so treat `000000` or any unknown value as "chip not reported", never as a warning. Only an exact `B3 60 14` or `85 60 14` may replace the saved setting.
- **On-Phone Profiles:** All profiles live on-phone (Melodee 1.6.1 MIDI-learn is RAM-only).
- **Audio Routing & Duplex Return *(hardened — Builder Check #5 & #10)*:**
  - Default output explicitly pinned to the Fold speakers and input to the FM-1's USB audio. `setPreferredDevice()` takes an `AudioDeviceInfo` (find the `TYPE_BUILTIN_SPEAKER` or `TYPE_USB_DEVICE` entry), and it is only a request: check `getRoutedDevice()`, listen for routing changes, and mute if a duplex firmware takes over the speaker.
  - **`Live FM-1 Monitor` defaults to OFF.** The FM-1 has its own speaker, and a copy 25–40 ms later sounds hollow or doubled.
  - **FM-1 Headphone Return** is offered on **all duplex firmwares** (`Melodee 1.6.1`, `Stock V16`, `FM1 Open`). When active, it sends **Tomo-generated audio only** (4 tape loops + Phone Sampler + Metronome + Master FX on those loops) to FM-1 USB playback and **hard-interlocks `Live FM-1 Monitor = OFF`** to prevent comb-filtering and Stock V16 USB Loopback howling. On Melodee its level is the FM-1's own `USB VOLUME` (50% by default), not `MASTER`; show that as a tip. *(Our call.)*
  - **Bluetooth A2DP output** is playback-only in v1: auto-disables `Live FM-1 Monitor` and shows a non-blocking recording-latency warning. *(Our call.)*
- **Single-Owner Capture Handoff *(hardened — Builder Check #4)*:**
  - `AudioCaptureManager` enforces **one active capture owner** (`USB_FM1 | FOLD_MIC | APP_PLAYBACK | IDLE`). Entering Fold Mic or App Playback sampling cleanly pauses FM-1 USB capture (and mutes speaker monitoring during Mic sampling by default, with an opt-in headphone-monitor toggle), then resumes USB capture automatically on exit. *(Our call.)*
  - **App playback capture** uses `MediaProjection` + `AudioPlaybackCaptureConfiguration`:
    - Order: consent, then `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION`, then register the callback and call `getMediaProjection()`. Consent is single use, so ask again for each session.
    - Match `USAGE_MEDIA` and `USAGE_GAME`, and call `excludeUid(Process.myUid())` so Tomo does not record its own sound. Do not combine that with `addMatchingUid()`, which throws.
    - The system stops capture when the screen locks (Android 15 QPR1 and later). In `onStop()`, keep what was recorded and return to USB. Test whether closing the Fold also locks it.
    - Silence usually means the app does not allow capture, not only DRM. Say "This app doesn't allow recording".
- **Foreground Service & Continuity:** `TomoForegroundService` keeps audio, MIDI, and USB/mic capture going across fold/unfold, brief app switching, and short screen-off moments. App playback capture is the exception: it ends at screen lock.
  - Start the service while Tomo is on screen. Android 17 blocks background audio for every app without a visible activity or a running foreground service.
  - Begin with the media playback type. Call `startForeground()` again to add microphone (after `RECORD_AUDIO` is granted) and media projection (after consent), both while Tomo is visible.

---

## 4. Approaches Considered & Chosen Architecture

| Approach | Summary | Pros | Trade-offs |
|---|---|---|---|
| **1. Pure Kotlin Audio Engine** | `AudioRecord` + low-latency `AudioTrack`, pre-allocated float buffers | Zero C++/NDK setup; fast builds; easy JVM tests | ~25–40 ms live round-trip; more sensitive to JVM jitter |
| **2. Hybrid Kotlin + C++/Oboe from Day 1** | NDK + CMake + JNI + AAudio/Oboe real-time render loop | Lowest latency (~12–20 ms); zero GC pauses | Heavy upfront NDK/JNI setup; slower first APK |
| **3. Swappable `TomoAudioEngine` — Kotlin DSP First, C++/Oboe Drop-In Ready *(Chosen)*** | Strict `TomoAudioEngine` boundary; ship v1 with zero-allocation Kotlin DSP | Fast, testable APK using preinstalled SDK; clean seam to swap *only* the audio backend to C++/Oboe if Fold 8 testing warrants lower latency | Slightly higher initial live monitor latency (~25–40 ms) until/if C++ backend is swapped in |

### Signal Graph & `TomoAudioEngine` Contract *(hardened — Builder Check #2)*
- **Canonical rate:** `48,000 Hz` stereo interleaved float32 (`blockSize` configurable: `128`/`256` frames), with automatic Hermite/cubic resampling from `44.1 kHz` USB inputs and imported audio files.
- **DRY loops + single shared post-loop FX bus:**
  - The 4 tape track buffers record **DRY** (raw FM-1 USB input and/or raw Sampler output) so overdubbing and undo never stack double reverb/delay, and saved per-track WAVs stay cleanly dry for remixing.
  - Summed track outputs (+ Sampler + live FM-1 monitor when `ON`) feed **ONE shared Master FX Rack**:
    `Filter (SVF LP/HP) → Compressor → Tempo-Synced Stereo Delay → Stereo Reverb → Tape Character/Warmth (single shared processor!) → -1 dBFS Brickwall Safety Limiter`. *(The tape came second until 2026-12-31. A note then drifted against its own echoes, which Emilio heard as warbly.)*
  - The **Tape Warmth** slider on `Tape` and **Tape Character** knob on `FX & Sample` are two views of the **exact same single processor** — never two stages in series. *(Our call.)*
  - Metronome clicks bypass the Master FX Rack so clicks stay crisp and dry.
  - A true brickwall limiter looks ahead by a few ms. Count that delay in the recording correction below. *(proposed)*
- **Clock drift:** The FM-1 and the phone run on separate clocks, so a fixed-ratio resampler slowly fills or empties the buffer and then clicks. Use an adaptive resampler that nudges its ratio from the buffer level. SLOOP, ORBIT and JAN3000 sit about 400 ppm above 44.1 kHz by their own source notes, and one FM-1 measured about 1,000 ppm above. Test 30 simulated minutes at ±1,500 ppm with no underrun and no overrun.
- **Recording delay correction (every route):** Someone playing along to a loop hears it late, and Tomo then hears them late. Without a correction, every overdub lands behind the beat.
  - FM-1 USB audio: shift back by output delay + input delay. Sampler and preview synth, which are made inside Tomo: shift back by output delay only. Shift each source before they are mixed onto a track.
  - Estimate the delays from `AudioTrack.getTimestamp()` / `AudioRecord.getTimestamp()`, and store a trim (`-80` to `+80 ms`, added to the estimate) per output route: speaker, FM-1 return, Bluetooth.
  - Add a one-tap calibration, for example FM-1 clicks against the metronome.
  - Schedule outgoing MIDI Clock and Start later by the output delay, so an FM-1 rhythm lines up with the phone's speaker and the same shift fits it. *(proposed)*
- **Memory:** The longest loop is 64 s (16 bars at 60 BPM). As stereo float32, four such tracks with undo plus 8 full samples need about 289 MB, more than many phones allow an app's Java heap. Store loops and samples as **16-bit in direct buffers** (about 145 MB, off that heap) and mic samples as mono. DSP stays float32. Undo swaps buffers and never copies audio on the audio thread. Check `getMemoryClass()` on the Fold.
- **When to move to C++/Oboe *(proposed)*:** more than 1 underrun in 10 minutes while folding and unfolding on the Fold 8.
- **Thread-safety & testability:** Lock-free ring buffers / atomic snapshots between UI/MIDI and audio thread; **zero heap allocations** inside `renderBlock()`. Deterministically testable on the JVM with no Android dependencies.

---

## 5. Product & UX Specification

### Persistent Shell & Fold-First Adaptation
- **Top Status Bar (hidden in Kid Lock):** USB-C firmware pill + UC25HQ80 flash badge (tap for device info, flash chip setting, or offline firmware override), live chord readout, Tempo pill (`BPM`, Tap Tempo, `INT` / `FOLLOW`, Metronome toggle + 4 beat dots), Output/Monitor toggle (`Fold Speakers`, `Live Monitor ON/OFF`, `FM-1 Return` on duplex firmwares), global **FM-1 Keys → Sampler** toggle badge, and **1-tap Kid Lock** icon.
- **4 Workspaces:** `Play`, `Tape`, `FX & Sample`, `FM-1`.
- **Z Fold 8 Layouts (two):**
  - **Unfolded (window 600 dp or wider):** Slim left rail + dual-pane layouts (`Play` beside mini `Tape` strip; `FX` beside `Sampler`; full faceplate on `FM-1`).
  - **Cover Screen (Compact):** Single-pane vertical thumb-friendly stack + bottom nav (no cramped 27-key micro-buttons).

### Kid Lock Mode *(our call)*
- 1 tap enters Kid Lock: hides navigation, Clear/Delete, FX, and settings; fills the screen with high-contrast, color-coded Chords + Strum Ribbon (or Scale/Sample pads) and gentle beat-synced visuals.
- Exit requires a **2-second continuous hold** on a subtle corner unlock button.
- Kid Lock hides Tomo's own buttons but cannot block Android's home and back gestures. Offer Android's screen pinning when it turns on.

### Workspace 1: `FM-1` — Visual Hardware Overlay (Option 1, user-decided)
- Schematic mirroring the physical FM-1 faceplate:
  - **Mini TFT Readout** (active firmware, page, chord/scene, live MIDI TX/RX ticker, `SysEx Sync` vs `CC Direct`).
  - **4 Top Encoders (`SELECT`, `ALGO`, `PRESETS`, `MASTER`)** showing faint printed label + bold firmware role (`MASTER` highlights USB-audio warning on FoMni-1).
  - **Page Buttons (`HOME`, `SEQ`, `FX`, `SEL`, `GLO`)** switching `KN1–KN4` banks (mirrored live via `announce.c` SysEx on FoMni-1 & LOOM-8).
  - **4 Rotary Dials (`KN1–KN4`)** — draggable MIDI CC controls on CC-capable firmwares; labeled `HW Knob · Live Sync` on FoMni-1.
  - **Remapped Function Strip (`ENV`, `LFO`, `ARP`, `PLAY`, `REC`, `OCT−/+`)** showing silkscreen + active role.
  - **27-Key Silicone Keyboard Map** (collapses cleanly to 4 quick pads + decoder cards on Cover Screen).

### Workspace 2: `Play` — Plain-English Instant Tap-to-Play (Option 2, user-decided)
- **FoMni-1:** Big chord buttons (`F, C, G, Dm, Am, Em, G7, Bb` + `Minor`, `+7th`, `Hold`) sending Ch 2 chord voicings + wide multi-touch **16-zone Touch Strum Ribbon** + Rhythm Play/Stop.
  - Send a chord change as one MIDI write: old notes off, then the new notes on. FoMni-1 re-reads the held notes as they arrive, so split writes can briefly sound a wrong chord.
  - The ribbon sends the Ch 3 white-key notes, one per string and each with its note-off, so each zone always plucks its own string. A Ch 1 note plucks whichever string is *nearest*, which can be the wrong one. *(proposed)*
- **Melodee / SLOOP / ORBIT / JAN3000 / FM1 Open:** Scale-locked chord/melody pads (key + scale picker, default C Major) + 4 Drum pads (Ch 10: `36, 38, 42, 39`). On Melodee, Ch 1 pads reach track 1 only when its `ROUT` is `CH1-4`; on `SEL` they reach the selected track. Show that as a tip.
- **LOOM-8:** 12 momentary/latching Throw pads (Ch 11 Notes `72–95`) + 8 Scene launcher pills (Ch 11 `PC 0–7`).
- **Stock V16:** Scale pads + optional **LED Key Guide** toggle (silent Notes `0–26` on `Effect Ch`).
- **Quick Sampler Strip:** Bottom row triggers loaded Tomo sample slots (`S1–S4`, expandable to `S1–S8`).

### Workspace 3: `Tape` — 4-Track Bar-Locked Loop Deck (Option B, user-decided)

> **Becomes `Groove`** *(Emilio, 2026-12-29: "Yes, replace Tape")*, after the full app's first test version. The four loops become four parts, Drums, Bass, Rhythm and Lead. Each is tapped in as steps, played live as notes, or recorded as sound, and is played by the phone or by the FM-1.
> The rules below stay for recorded sounds and for the clock. A live part loops exactly as played; tidying is optional, afterwards, and picked by ear. In `Groove` each part has its own switch for who plays it, so the phone's sounds do not go quiet there when an FM-1 is plugged in; on `Play` they still do.
> Design, pictures and build order: [Groove plan](../plans/2026-12-30-groove.md). Until it is built, this section describes the app.

- **Master Loop Header:** `2 / 4 / 8 / 16` bars, segmented bar/beat progress bar, and **Clock Mode**:
  - `INT` *(default, our call)*: Tomo runs master clock (60–200 BPM), metronome, sends MIDI Clock + Start/Stop out, and ignores incoming clock. Melodee follows it only when its `GLO > GLOBAL > CLK` is set to `USB` (its default is `INT`); show that as a one-line tip.
  - `FOLLOW` *(hardened — Builder Check #7, revised after the Claude Duet review)*: **clock ticks set the tempo; only a transport message or a tap starts the tape.** Melodee on `INT` (its default) sends clock even while stopped, so starting on ticks alone would run the tape as soon as it is plugged in. *(Our call.)*

    | Message | Tomo does |
    |---|---|
    | Clock `F8` | Follows the tempo, smoothed so jitter does not become pitch wobble. Starts nothing. |
    | Start `FA` | Starts at Bar 1 Beat 1. |
    | Song Position `F2` | Moves to that position, wrapped to the loop length. |
    | Continue `FB` | Starts from the current position. |
    | Stop `FC` | Stops the tape and keeps the position. |
    | **`Sync Bar 1`** tap | Starts, or re-anchors, at Bar 1 when ticks arrive with no Start. |
- **4 Large Cassette Loop Pads:**
  - `EMPTY` → tap arms `WAIT (Next Bar 1)` → auto-records on next Bar 1 wrap → auto-loops on loop-length wrap (or immediately on second tap). Tap `PLAYING` to toggle `MUTED`. While armed, keep a short pre-roll so a first note played slightly early is not cut off. *(proposed)*
  - Secondary controls (hidden in Kid Lock): Overdub toggle + 1-level Undo snapshot, Track Volume, Loop Length Multiplier, Record Source (`FM-1 + Sampler`, `FM-1 Only`, `Sampler Only`), Guarded Clear.
- **BPM Changes, Loop Resizing & `Tape Stop` *(hardened — Builder Check #3)*:**
  - **BPM changes / `FOLLOW` drift:** True cassette **Varispeed** (proportional speed + pitch shift via cubic interpolation — no heavy time-stretcher). This changes key: 120 to 130 BPM raises recorded loops by about 1.4 semitones, so they clash with the live FM-1. Once any track holds a loop, show a warning before a tempo change.
  - **Master loop resize:** Growing (`4 → 8` bars) auto-tiles shorter tracks cleanly; shrinking (`8 → 4` bars) plays the first 4 bars non-destructively without erasing the tail.
  - **`Tape Stop`:** Momentary hold brakes **only the 4-track tape loop bus** (`1.0× → 0.0×` over ~450 ms, springs back up on release) while **keeping master/MIDI clock running steadily underneath** (muting metronome clicks during brake) so connected FM-1 sequencers stay locked on release. The loop falls behind during the brake, so on release jump it to the master position under a short crossfade as it spins up. *(Our call.)*
- **Shared Warmth Slider:** Bound 1:1 to the Master FX Rack's Tape Character processor.

### Workspace 4: `FX & Sample` — Plain-English FX Rack & Phone Sampler (Option 2)
- **Master FX Rack:** Filter (SVF LP/HP + Res), Tape Character/Warmth (shared with `Tape`), Compressor + `-1 dBFS` brickwall limiter, Tempo-Synced Stereo Delay (`1/8, 1/8D, 1/4, 1/4D, 1/2`), Stereo Reverb, 5 Vibe Presets (`Clean`, `Warm Cassette`, `Dreamy Harp`, `Dub Echo`, `Lo-Fi Toy`), plus touch X/Y pad (Phone FX or FM-1 CC).
- **Built-in Phone Sampler (8 RAM slots × 30 s cap at 48 kHz — *our call*):**
  - 3 sources (single-owner handoff): Fold Mic, Local Audio File (SAF + `MediaCodec`), Internal App Playback (`MediaProjection` + `AudioPlaybackCaptureConfiguration`).
  - Waveform Start/End trim, One-Shot / Loop / Gate modes, Reverse, Normalize.
  - **Play Modes:** 8 Touch Pads **OR** **Chromatic Keyboard Mode** (polyphonic up to 6 voices), from on-screen keys on any firmware or the FM-1's keys on keyboard firmwares.
  - **FM-1 Keys → Sampler Routing *(hardened — Builder Check #6)*:** Enabled via an explicit global toggle badge (stays armed while switching to `Tape` to record; 1-tap to disarm).
    - **Melodee and other keyboard firmwares:** real chromatic keys, on **Ch 1** (configurable `1–16`).
    - **FoMni-1:** labeled **"Strum your sample"**. Its 16 white keys strum the current chord and its 11 black keys pick chords, so they cannot play a sample note by note. Listen to **Ch 1 only**: each string plays the sample at that chord note's pitch. FoMni-1's `MIDI out` setting must be on (it is by default).
    - While armed, auto-switches Tape record source to `Sampler Only` (muting live FM-1 USB audio in Tomo) and shows a 1-line Local-Off / speaker-mute tip. *(Our call.)*

### Offline Sessions & WAV Export *(our call)*
- Finished recordings are also kept as "Your last jam", offered at the next start if Tomo was closed without saving.
- Save/load sessions locally (`filesDir/sessions/<id>/`: atomic `session.json` + 4 dry track WAVs + sample slot WAVs).
- 1-tap stereo mix export (wet through Master FX Rack) to `Music/Tomo/` via `MediaStore` as 16-bit 48 kHz `.wav` + Android Share Sheet.

### Unplugged / Standalone Mode *(confirmed by Emilio)*
Without the FM-1 connected, **Tomo works fully standalone**:
- **Phone Sampler:** Record from Fold mic, import audio files/voice memos, or capture capturable app audio; play from the 8 touch pads OR on-screen chromatic keyboard.
- **`Play` Pads:** Driven by a lightweight built-in polyphonic preview synth (warm electric-piano/harp) + 4-drum voice in `:core:audio` so Chord Pads, Strum Ribbon, and Drum Pads make music offline anywhere. It **auto-mutes once an FM-1 is identified and its MIDI port is open**, not when any cable goes in, and held notes fade out. Unplugging brings it back.
- **4-Track Loop Deck + Metronome + Tape Stop + Phone FX Rack:** Record and layer the Sampler and Preview Synth onto Tracks 1–4, apply Compression/Delay/Reverb/Filter/Warmth, save sessions, and export WAVs.

Plugging in the FM-1 over USB-C seamlessly hands `Play` over to FM-1 MIDI, enables USB FM-1 audio capture + Hardware Overlay (`FM-1`), and lets the FM-1's physical 27 keys play Tomo's samples (chromatically on keyboard firmwares, strummed on FoMni-1).

---

## 6. Module Architecture & Data Flow

```mermaid
flowchart LR
    subgraph Hardware ["Hardware & Phone Inputs"]
        FM1M["FM-1 USB-C MIDI / SysEx"]
        FM1A["FM-1 UAC1 Audio (44.1 / 48 kHz)"]
        MIC["Fold Mic / Audio Files / App Playback"]
    end

    subgraph DataMidi [":data:midi"]
        MIDI["UsbMidiTransport\n(MidiManager + Worker)"]
    end

    subgraph DataAudio [":data:audio"]
        CAP["AudioCaptureManager\n(Single-Owner Handoff: USB | Mic | App)"]
        OUT["AndroidAudioHost\n(Speaker Default / Duplex Return)"]
        SVC["TomoForegroundService"]
    end

    subgraph DataStorage [":data:storage"]
        STORE["SessionStore & WavExporter\n(Atomic filesDir + MediaStore)"]
    end

    subgraph Core [":core:* (Pure Kotlin JVM)"]
        PROTO[":core:midi\nParser, Clock, ChordDetector,\nIdentity, SysEx Allowlist, announce.c"]
        PROF[":core:profiles\nFoMni1, Melodee16, Sloop, Orbit,\nLoom8, Jan3000, V15/V16, Open"]
        DSP[":core:audio\nTomoAudioEngine (48 kHz),\nDRY 4-Track Looper, 8-Slot Sampler,\nShared Post-Loop FX Rack, Tape Stop"]
    end

    subgraph UI [":app (Jetpack Compose + M3 Adaptive)"]
        FOLD["Fold-First UI\nUnfolded | Cover Screen\nPlay · Tape · FX & Sample · FM-1 · Kid Lock"]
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

- **`:core:contracts`** and **`:core:fakes`** *(pure Kotlin JVM, shared)* — the types both builders use, and stand-ins for tests and debug builds. See the [build plan](../plans/2026-12-29-tomo-build-plan.md), Sections 2 and 3.
- **`:core:midi`** *(pure Kotlin JVM)* — Streaming parser, bounded discontinuity inbox, echo suppressor (with the FoMni-1 rule), outbound SysEx allowlist, MIDI Clock + `FOLLOW` phase tracker (Start, Continue, Stop, Song Position, `Sync Bar 1`), chord detector, two-step identity parser, `F0 7D 53 52` Screen Reader client.
- **`:core:profiles`** *(pure Kotlin JVM)* — Declarative `FirmwareProfile` definitions matching `docs/research/fm1-technical-brief.md` exactly.
- **`:core:audio`** *(pure Kotlin JVM)* — `TomoAudioEngine` interface, lock-free command queue, zero-allocation `KotlinDspEngine` (48 kHz stereo float32), adaptive Hermite/cubic resampler, per-source recording delay correction, dry 4-track varispeed looper with 1-level undo & loop-bus Tape Stop, 8-slot 6-voice sampler, lightweight unplugged preview synth + 4-drum voice (auto-mutes once the FM-1 is identified), and single shared post-loop FX rack (incl. `-1 dBFS` limiter).
- **`:data:midi`**, **`:data:audio`**, **`:data:storage`** *(Android libraries; split of the former `:data:android`, so the two work tracks do not edit the same module)*
  - `:data:midi` — `UsbMidiTransport`.
  - `:data:audio` — `UsbAudioDeviceFinder` (warns when the FM-1 sends more than 2 channels: LOOM-8, or Melodee with `USB INPUT` on `4 TRACKS`), single-owner `AudioCaptureManager`, `PlaybackCaptureBridge`, `FileSampleDecoder`, `AndroidAudioHost`, `TomoForegroundService`.
  - `:data:storage` — `SessionStore`/`WavExporter`.
- **`:app`** *(Android app)* — Single-activity Compose UI + Material 3 Adaptive, `TomoViewModel`, Kid Lock, 4 workspaces.

---

## 7. Locked v1 Scope Decisions *(confirmed by Emilio)*

Everything raised by the independent builder review is resolved:

1. **Fixed built-in firmware profiles + saved X/Y CC presets per firmware in v1** (full user custom MIDI-learn editor deferred to v1.1).
2. **Built-in lightweight preview synth + 4-drum voice in `:core:audio`** so `Play` chord pads, the Strum Ribbon, and standalone Sampling/Looping all work offline with no FM-1 connected (auto-mutes once the FM-1 is identified).

**Changed by the Claude Duet review, merged on Emilio's word on 2026-12-29:** the 90° Tabletop layout is dropped, because the regular Z Fold 8 does not support Flex Mode. v1 has two layouts, Unfolded and Cover Screen.

**Added by Emilio on 2026-12-29:** `Groove` replaces `Tape` as Workspace 3, with a step grid and live notes for four parts, and live playing is never moved to the grid unless he asks. See Workspace 3.

---

## 8. Minor Calls Made for You to Check

All of these are **our calls** — easy to adjust before scaffolding:
- **Dry loop tracks + one shared post-loop FX bus** (single Tape Warmth/Character processor; dry saved track WAVs; wet exported mixes).
- **Varispeed tape response** on BPM changes + non-destructive loop resizing + `Tape Stop` braking only the 4-track loop bus while keeping master/MIDI clock locked.
- **Single-owner capture handoff** (pausing USB FM-1 capture cleanly while recording Mic or App Playback).
- **`FM-1 Headphone Return`** on all 3 duplex firmwares (`Melodee 1.6.1`, `Stock V16`, `FM1 Open`), sending Tomo-only audio and hard-interlocking `Live Monitor = OFF`.
- **Global `FM-1 Keys → Sampler` toggle** defaulting to Ch 1 only (chromatic on keyboard firmwares, "Strum your sample" on FoMni-1; auto-sets Tape source to `Sampler Only` while armed).
- **`Live FM-1 Monitor`** starts OFF.
- **`FOLLOW` mode** takes tempo from clock ticks and starts only on Start, Continue, or a `Sync Bar 1` tap.
- **Bluetooth A2DP** treated as playback-only (auto-disables Live Monitor). The recording delay trim (`-80` to `+80 ms`) applies to every output route, not only Bluetooth.
- **48 kHz internal rate**, **8 RAM sample slots × 30 s cap**, **1-tap Kid Lock**, **Offline Sessions + WAV Export**, and repo path `/home/antigravity/EmilioEH/tomo`.

---

## 9. Checks the Plan Must Include

1. **First hardware test, before most of the UI:** plug in the FM-1, record 10 minutes, and measure round-trip delay, clock drift, and dropouts.
2. **Agree the shared seams first:** the types both builders use go into `:core:contracts` in one small PR before either track starts (plan task C1).
3. **JVM tests:** SysEx allowlist (split writes, realtime bytes inside a message), identity (both answers, missing second answer, unknown chip bytes), `FOLLOW` with Melodee's stopped clock, FoMni-1 echoes, ±1,500 ppm drift, recording delay correction, and Tape Stop rejoining the beat.
4. **On the Fold 8 (Android 17):** background audio, screen lock during app capture, closing the phone mid-recording, and output staying on the phone speaker when a duplex firmware is plugged in.

---

## 10. What's Left to the Builder

- Exact Gradle version catalog (`libs.versions.toml`), Compose BOM, Material 3 Adaptive, WindowManager, Coroutines/Serialization versions targeting SDK 35/36 & Java 21.
- Material 3 visual theme tokens, typography, icons, and gentle beat-pulse animations.
- Exact DSP filter coefficients, reverb topology, compressor attack/release curves, and wow/flutter math (meeting zero-allocation, no NaN/Inf, `-1 dBFS` limiter invariants).
- Exact `session.json` schema fields/versioning and JVM unit test suite layout (plus optional integration tests against `joakimeriksson/fm1-emu`).
