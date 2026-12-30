# M-VAVE FM-1 Technical Reference Brief

Verified against primary-source firmware repositories, `ekim-pl/android-fm1-flasher`, `joakimeriksson/fm1-emu`, and Android 14+ platform documentation (December 2026). This document is the authoritative protocol reference for Tomo's `:core:midi` and `:core:profiles` modules. Identity, key, clock, and flash-chip details were rechecked against firmware source on 2026-12-29 ([review](../reviews/2026-12-29-claude-duet-spec-review.md)); nothing here has been run on Tomo's own FM-1 yet.

---

## 1. Upstream Reference Repositories

| Repository | Purpose |
|---|---|
| `m-vave/fm1_open` | Official M-VAVE open firmware (`app/midi_router.c`, `sdk/include/fm1_audio_io.h`, `app/transfer.c`), workbench at `open.m-vave.com/fm1-workbench` |
| `charlesvestal/fm1-fomni` | FoMni-1 0.5.1 Omnichord chord harp (`firmware/src/app/ui.c`, `main_fm1.c`, `announce.c`, `usb.c`, `firmware/hal/fm1_flash_ok.h`) |
| `keremimo/melodee` | Melodee 1.6.1 (`firmware/src/midi_control.c`, `midi_knobs.c`, `usb_audio_desc.h`, `tests/flash_id_test.c`, `docs/BLE_MIDI.md`) |
| `isod89/sloop-fm1` | SLOOP 2.8.5+ (`GUIDE.md`, `SLOOP.md`, `firmware/src/usb.c`, `firmware/src/seq.c`) |
| `dspaudio/orbit` | ORBIT 1.0.0 / 1.0.1B (`README.md`, `docs/MIDI-CONTROL.md`) |
| `charlesvestal/fm1-loom` | LOOM-8 (`README.md`, `docs/MANUAL.md`) |
| `JanSchulten/JAN3000-M-Wave-Firmware` | JAN3000 v0.3-alpha (`README.md`, `firmware/src/midi_control.c`) |
| `hugelton/Felucca` | Felucca base firmware & issue #320 (UC25HQ80 JEDEC ID reporting) |
| `ekim-pl/android-fm1-flasher` | Android 14+ Kotlin/Compose USB MIDI, `XyParameters.kt`, `PanelStream.kt`, `Protocol.kt`, `PanelSession.kt`, `Fm1BaseMirror.kt` |
| `joakimeriksson/fm1-emu` | Native/WASM FM-1 emulator (`fm1-live` with virtual MIDI I/O & remote socket — useful for automated testing) |

---

## 2. `0x11` Identity Handshake & Flash Chip Check

Patterned on `ekim-pl/android-fm1-flasher`'s `Protocol.kt` and `hugelton/Felucca` issue #320:

- **Query frames (host → device):**
  ```text
  Short: F0 00 32 45 00 00 00 40 7F F7
  Full:  F0 00 32 45 08 00 00 40 00 7E 01 F7
  ```
  *(M-VAVE SysEx envelope using 7-bit `pack7`/`unpack7` encoding. The full query is the same command with the one-byte body `01`.)*
  - Firmwares on the current shared base (FoMni-1, LOOM-8, Felucca) answer the **short** query with the name plus the first three digits only, and the **full** query with everything. FoMni-1 0.5.1: `FM-1_800`, then `FM-1_8000501`.
  - Send the full query when the short answer is a name plus three digits. Stock firmware, Melodee 1.6.1, and older builds do not answer it, so allow for silence.
- **Reply payload (`ota_reply_identity()`, `cmd 0x11`):**
  Unpacks to a **27-byte payload**:
  - **Bytes `0..23`:** ASCII firmware identity, ended by the first `0x00`. *(Older stock firmware puts a second, encoded identity field in bytes `8..26`; `android-fm1-flasher`'s `Protocol.kt` shows how to read it.)*
  - **Bytes `24..26`:** reserved for the flash chip's JEDEC ID, but **no firmware we checked fills them in**. FoMni-1 0.5.1, Melodee 1.6.1, and the current SLOOP, ORBIT, JAN3000, LOOM-8, and Felucca sources all send zeros. LOOM-8 leaves them empty on purpose, because some installers reject the reply otherwise. Stock and FM1 Open are unconfirmed.
    - `0xB36014` → **UCUN UC25HQ80** (1 MiB — newer units sold since autumn 2026, including Emilio's unit)
    - `0x856014` → **Puya P25Q80** (1 MiB — earlier units)
    - Anything else, zeros included → **chip not reported**. Never show it as a warning.
- **Known Firmware Identities & USB Names.** Check the USB product name first, then the identity:

  | Firmware | USB product name | Identity |
  |---|---|---|
  | FoMni-1 | `FoMni FM-1` | `FM-1_800` (short), `FM-1_8XXYYZZ` for release X.Y.Z (full) |
  | Melodee 1.6.1 | `Melodee FM-1` | `FM-1_91061` |
  | LOOM-8 | `LOOM-8 FM-1` | `FM-1_10XXYYZZ`; dev builds `FM-1_1000` |
  | LOOM-8 SD (memory-card build) | `LOOM-8 SD FM-1` | `FM-1_16XXYYZZ` |
  | JAN3000 (`v0.3-alpha`+) | `Felucca` | `FM-1_953` |
  | SLOOP, ORBIT, Felucca | `Felucca` | `FM-1_900` for all three *(newer Felucca releases: `FM-1_91X`)* |
  | FM1 Open | unconfirmed | `FM1_OFFICIAL_OPEN`, `FM1_COMMUNITY_<n>`, or `FM-1_80000xx` (for example `FM-1_8000014`) |
  | Stock V15 / V16 | unconfirmed | `FM-1_015` / `FM-1_016` |

  - **`FM-1_80000xx` overlaps FoMni-1's `8XXYYZZ` pattern.** Test for FM1 Open first; FoMni-1's first release was already `FM-1_8000100`.
  - **SLOOP and ORBIT cannot be told apart by name or identity.** `ORBIT FM-1` is only its Bluetooth name. They do answer the read-only editor `INFO` request `F0 7D 46 4C 01 F7` with a version string, such as `FELUCCA SLOOP 2.8.5` or `FELUCCA ORBIT 1.0.0`. Tomo uses it only if that allowlist entry is accepted (design spec, Section 3); otherwise it asks and remembers.
  - SLOOP before 2.8.5 saves to RAM only on UC25HQ80. Show an informational note when the version is unknown.
- **Blocked OTA / UBOOT Prefixes (NEVER emit from Tomo):**
  - `F0 22 24 35 7F F7` (enter firmware update / OTA mode)
  - `F0 22 24 35 7D F7` (enter ROM UBOOT mode)
  - Melodee, SLOOP, ORBIT, and JAN3000 also take editor commands under `F0 7D 46 4C`, some of which erase samples or presets.
  - So `:core:midi` uses an **allowlist**, not a blocklist: only the exact messages listed in the design spec, Section 3, may go out. Firmware skips realtime bytes inside a SysEx and still acts on it, so the filter must too.

---

## 3. Screen Reader SysEx Protocol (`announce.c`)

Shared byte-for-byte between **FoMni-1** and **LOOM-8** (from `fm1-base/device/announce.c`). When no listener sends `HELLO`, the firmware emits zero bytes on this protocol.

- **Framing:** `F0 7D 53 52 <cmd> <arg/flags> [payload bytes & 0x7F...] F7`
  *(Manufacturer ID `7D`, ASCII `"SR"` = `53 52`; no checksum; 7-bit clean.)*
- **Host → Device commands:**
  - `HELLO` (`cmd = 0x01`): `F0 7D 53 52 01 01 F7` — send on connect and repeat every **~2 s** (firmware expires listener after **5 s** of silence).
  - `BYE` (`cmd = 0x02`): `F0 7D 53 52 02 00 F7` — stop streaming on disconnect.
  - `WHERE` (`cmd = 0x03`): `F0 7D 53 52 03 00 F7` — request immediate full-screen readout.
- **Device → Host messages:**
  - `HELLO` (`cmd = 0x01`): `ver`, `name`, `0x00`, `words_url` (7-bit ASCII).
  - `SAY` (`cmd = 0x10` / `16`): `flags` byte + up to **240 bytes** of 7-bit ASCII text:
    - `flags` bit 0 (`0x01`, `ANN_NOW`): interrupt/newest value (e.g., knob turn, page switch, chord change).
    - `flags` bit 1 (`0x02`, `ANN_KEEP`): warning/error (do not discard on next update).

---

## 4. Per-Firmware MIDI, CC, Key & USB Audio Specs

### 4.1 FoMni-1 (`0.5.1`, `charlesvestal/fm1-fomni`)
- **MIDI IN (USB & TRS):**
  - **Ch 1 (`0x90`, vel > 0):** Plucks the string (`0..15`) nearest to the incoming note, then sends out *that string's* note, which can differ from the one received.
  - **Ch 2 (`0x91`/`0x81`):** Polyphonic chord detection (`kb_held` bitset) — send triad/7th voicing notes on Ch 2 to select any major, minor, 7th, or m7 chord (note: `ENV`/`LFO` chord modifiers are **not** exposed directly as Ch 3 buttons outside the black key map, so sending Ch 2 chord voicings handles arbitrary chord qualities cleanly). Send a chord change as one write, old notes off then new notes on, or a wrong chord can sound briefly. FoMni-1 sends the chord back on Ch 2 in its own voicing.
  - **Ch 3 (`0x92`/`0x82`):** Notes **`53..79` (`F3..G5`, `k = note - 53`)** emulate all **27 physical keys** — white keys strum strings `0..15`; black keys press chord buttons `F, C, G, Dm, Am, Em, G7, E7, D7, Bb, A7` (the default set). Each white key maps to exactly one string. A key must get its note-off before it can play again.
  - **Realtime:** Clock `0xF8`, Start `0xFA` (clears Sync Start arm), Continue `0xFB`, Stop `0xFC`.
  - **NO CC or Program Change input.**
- **The keys are not a piano:** the 16 white keys strum the current chord (Ch 1 out) and the 11 black keys pick chords (Ch 2 out). They cannot play a sample chromatically.
- **MIDI OUT (USB):** on by default; the `GLO` page's `MIDI out` can turn it off.
  - Ch 1 strings, Ch 2 chord, Ch 3 bass, Ch 10 drums (`36` kick, `38` snare, `42` closed hat, `51` ride, `75` claves) + Clock/Start/Stop when running internal tempo.
- **USB Audio (UAC1):**
  - Capture-only stereo **44.1 kHz fixed, 16-bit**.
  - **Quirk:** `master_q12` scales the signal before `uac_tap`, so turning physical `MASTER` to 0 silences USB audio too. Plugging a 3.5 mm silent plug/headphones into the FM-1 mutes its internal speaker while keeping USB audio active.
- **Pages & Knobs (synced via `announce.c`):**
  - `HOME` (Play): `Voice 1`, `Voice 2`, `Sustain`, `Chord level`
  - `SEQ` (Rhythm): `Rhythm` (10 OM-84 styles), `Tempo` (60–240), `Drums`, `Auto bass`
  - `FX` (Sound): `Reverb`, `Space`, `Width`, `Chord rev`
  - `SEL` (Chords): `Root`, `Type`, `Transpose` (-6..+6), `Octave` (-1..+1)
  - `GLO` (Setup): `Tune`, `MIDI out`, `Lights`, `Strings` (`Ring`/`Follow`)
  - Top encoders: `SELECT` = Tempo, `ALGO` = Rhythm, `PRESETS` = Transpose, `MASTER` = Volume (+ USB!).
  - Buttons: `ENV` = Minor, `LFO` = 7th, `ARP` = Chord Hold, `PLAY` = Rhythm Play/Stop, `REC` = Sync Start, `OCT−/+` = Strum Octave.
- **UC25HQ80 (`0xB36014`):** Supported (`firmware/hal/fm1_flash_ok.h`).

### 4.2 Melodee (`1.6.1`, `keremimo/melodee`)
- **Tracks:** 4 synth/MIDI parts + 4 dedicated MIDI-only tracks; 64-section songs, 16 patterns/track, 32 projects, 27 punch FX, AUTO/AUTO2 harmony.
- **Standard CCs:**
  - `1` Mod wheel, `5` Glide, `7` Level, `10` Pan, `64` Sustain, `71` Engine Res/Q, `72` Release, `73` Attack, `74` Engine Cutoff / Track Filter, `75` Decay, `120` All Sound Off, `121` Reset All Controllers, `123` All Notes Off.
  - RPN 0 (`CC 101=0, 100=0, 6=semis, 38=cents`) pitch bend range (`0–24` st).
  - `91`, `93` and `94` do nothing on Melodee. `71` and `74` only work on sounds with a filter of their own (`midi_parameter()`).
- **Optional 8-Knob CC Profiles (`midi_knobs.c`):**
  - Profile 1: `[16, 17, 18, 19, 80, 81, 82, 83]`
  - Profile 2: `[74, 71, 76, 77, 93, 18, 19, 16]`
- **MIDI-Learn:** 16 slots, **RAM-only (lost on power-off)**. Excludes `0, 1, 6, 11, 32, 38, 64, 96–101, 120–127`.
- **MIDI OUT:** Notes, Clock, Start/Stop, **Song Position Pointer + Continue** (USB & BLE).
- **Clock:** `GLO > GLOBAL > CLK` defaults to `INT`, where Melodee sends MIDI clock **even while stopped**, so ticks alone do not mean "playing". It follows incoming clock only with `CLK` on `USB`. Its release notes say clock out was not yet tried with real gear.
- **Channel routing:** `GLO > SYSTEM > ROUT` on `CH1-4` sends Ch 1–4 to tracks 1–4; on `SEL` every channel goes to the selected track.
  - The keys send on the channel of the track that is picked (`README.md`), so with `sampleKeysChannel = 1` they play samples only while track 1 is picked. `GLO > SYSTEM > DRUM` (10 from the factory) names a channel that plays the first track with a DRUM sound, **but only inside the range `ROUT` lets in** (`seq.c`, `midi_track`): with the factory `CH1-4`, Channel 10 is dropped before that rule is reached. A new project has the 808 kit on track 4, so Tomo's drum pads send on Channel 4. With `ROUT` on `SEL` they play the selected track instead.
- **USB Audio (UAC1):** **Full duplex**, **44.1 kHz fixed**, 16/24-bit stereo playback (FU5 master mute/vol) + stereo or 4-ch capture (pre-MASTER; 4 channels when `USB INPUT` is `4 TRACKS`). Playback level is the HOME-held menu's `USB VOLUME` (default 50%), not `MASTER`. Its audio clock is not locked to USB.
- **BLE MIDI (deferred to v2):** `Melodee XXXX`, LE Legacy Pairing, 27-octet PDU, no SysEx.
- **UC25HQ80 (`0xB36014`):** Supported (verified by `tests/flash_id_test.c`).

### 4.3 SLOOP (`2.8.5+`), ORBIT (`1.0.0 / 1.0.1B`), JAN3000 (`v0.3-alpha`)
- **Felucca Standard CC Map (0–127 absolute):**
  - `5` Glide, `7` Level (drum ch: DRUMS LVL), `10` Pan, `11` Expression (SLOOP 2.7.1+), `64` Sustain, `71` Res/Q, `72` Release, `73` Attack, `74` Cutoff/Brightness (or Track Filter where no engine cutoff), `75` Decay, `91` Reverb send, `93` Chorus send, `94` Delay send, `121` Reset All.
  - Bank Select `CC 0` + Program Change (`0`-based) loads presets/kits.
  - 16 persistent MIDI-learn slots (SLOOP/ORBIT; excludes `0, 1, 6, 11, 32, 38, 64, 96–101, 120–127`).
- **USB Audio (UAC1):** Capture-only stereo **44.1 or 48 kHz** (built-in 48 kHz resampler in SLOOP/ORBIT). Their source notes put the FM-1's audio clock near 44,117.6 Hz, about 400 ppm fast; FoMni-1's notes record one measured at about 44,145 Hz. Tomo's resampler must adapt to this.
- **Clock out (off by default):** SLOOP (`GLO > MIDI 3 > CLOCK = OUT`) sends clock while stopped too, like Melodee. ORBIT uses `GLO > SYSTEM > SYNC = OUT`.
- **Notes:**
  - SLOOP `< 2.8.5` is RAM-only on UC25HQ80; `2.8.5+` supported.
  - ORBIT `1.0.1B` (`orbit-ble.fwsc`) drops 171 KB melodic built-in samples for BLE radio stack.
  - JAN3000 `v0.3-alpha` adds J-6 chord phrases, 16 scenes, 2 FX tracks, and UC25HQ80 ID (upstream marks hardware test pending; avoid `v0.2-alpha`).

### 4.4 LOOM-8 (`charlesvestal/fm1-loom`)
- **MIDI Channels:** Tracks 1–8 default Ch `1–8`; Ch `12–16` address whichever track is currently selected. Kit sounds start at note `36..46`.
- **Context-Following Page Knobs:** **`CC 113, 114, 115, 116`** (on any channel) turn the 4 knobs of whichever page is open on the FM-1.
- **Ch 11 Scenes:** `Program Change 0–31`.
- **Ch 11 Live Throws** (hold note to activate; drum throw / melodic throw):
  - `mute` `72 / 84`, `warble` `73 / 85`, `stutter` `74 / 86`, `pan` `75 / 87`, `repeat` `76 / 88`, `echo` `77 / 89`, `octave` `78 / 90`, `build` `79 / 91`, `chop` `80 / 92`, `floor` `81 / 93`, `ring` `82 / 94`, `jumble` `83 / 95`.
- **SysEx:** Shares `announce.c` Screen Reader SysEx (`F0 7D 53 52`) and supports `fm1-base` mirror protocol (`0x50–0x54`).
- **USB Audio (UAC1):** Defaults to **10 channels** (1–2 mix + 3–10 stems) at 44.1 kHz; switch `USB AUDIO` to **Stereo** (44.1/48 kHz) inside LOOM-8 settings for Android phone recording.
- **UC25HQ80 (`0xB36014`):** Supported (`fm1-base` PR #35).

### 4.5 Stock V15 / V16 (`FM-1_015` / `FM-1_016`)
- **FX CC Bank (24 CCs, non-127 ceilings!):**
  - **V15:** starts at **`CC 0`** (`0..23`)
  - **V16:** starts at **`CC 70`** (`70..93`) on `Effect Ch` (default Ch 1)
  - Layout (`base + offset`, scaling `(position * max + 63) / 127` from `XyParameters.kt`):
    - **Filter** (`+0..3`): On/Off (`max 1`), Type (`max 2`), Cutoff (`max 107`), Q (`max 10`)
    - **Reverb** (`+4..7`): On/Off (`max 1`), Type (`max 2`), Decay (`max 100`), Mix (`max 100`)
    - **Delay** (`+8..11`): On/Off (`max 1`), Decay (`max 100`), Rate (`max 100`), Mix (`max 100`)
    - **Distortion** (`+12..15`): On/Off (`max 1`), Gain (`max 100`), Tone (`max 100`), Level (`max 100`)
    - **Chorus** (`+16..19`): On/Off (`max 1`), Freq (`max 100`), Depth (`max 100`), Mix (`max 100`)
    - **Phaser** (`+20..23`): On/Off (`max 1`), Freq (`max 100`), Depth (`max 100`), Mix (`max 100`)
- **V16 Extras:**
  - 8 multitimbral parts sharing 20 dynamic voices.
  - `CC 7` master volume (known quirk: overrides system output volume in V16!), `CC 11` expression.
  - **Silent LED Key Control:** Notes **`0–26`** on `Effect Ch` light the 27 silicone key LEDs individually (fixed left-to-right regardless of octave/transpose; vel > 0 on, vel 0/NoteOff off; does not trigger synth).
  - DX7 32-voice bank SysEx import **and** export (V15 is import-only).
  - Duplex USB audio with **USB Loopback** toggle (must be warned/interlocked if `FM-1 Headphone Return` is active).
- **UC25HQ80 (`0xB36014`):** Supported.

### 4.6 M-VAVE FM1 Open (`m-vave/fm1_open`)
- 8 tracks (default Ch 1–7, Ch 10 drums); duplex USB audio (`fm1_usb_audio_read` / `write`); DX7 library import/export.
- Per-engine CC banks (from `XyParameters.kt`):
  - Track base: `7` Vol, `10` Pan, `11` Expr, `91` Reverb Send; Synth adds `64` Sustain; LFO `1` Depth.
  - `OPEN_303`: `74` Cutoff, `71` Resonance, `75` Decay, `1` Env Mod, `5` Slide.
  - `OPEN_FM`: `1` Vibrato, `2` Breath, `4` Foot.
  - `OPEN_PSG`: `72` Release, `74` Noise.
  - `OPEN_PLUCK`: `72` Release, `74` Brightness, `75` Decay.
  - `OPEN_DRUMS`: LFO + track base.
- **UC25HQ80 (`0xB36014`):** Supported.

---

## 5. Android 14+ Platform Notes

The Fold 8 ships with Android 17, so test there as well as on 14.

- **USB MIDI:** `MidiManager.getDevicesForTransport(TRANSPORT_MIDI_BYTE_STREAM)` filtered to `TYPE_USB` + `DeviceCallback` avoids Android 11+ `UsbManager` "always allow" prompt failures on composite audio-capture USB devices.
- **USB Audio routing:** Pass `setPreferredDevice()` the `AudioDeviceInfo` whose type is `TYPE_USB_DEVICE` (record) or `TYPE_BUILTIN_SPEAKER` (play), so duplex FM-1 firmwares do not take over the phone's speaker. It is a request, not a guarantee: check `getRoutedDevice()` and listen for routing changes.
- **Background audio (Android 17):** Every app needs a visible activity or a running foreground service to play audio, so start `TomoForegroundService` while Tomo is on screen ([source](https://developer.android.com/about/versions/17/changes/bg-audio)).
- **Internal Playback Capture:** `MediaProjectionManager.createScreenCaptureIntent()` → start foreground service with `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION` **before** calling `getMediaProjection()` → `AudioPlaybackCaptureConfiguration` (`USAGE_MEDIA`, `USAGE_GAME`). Single-use token per capture session.
  - Only media, game, and unknown usage can be captured, and any app can opt out (`allowAudioPlaybackCapture="false"`). Both give silence ([source](https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration)).
  - Tomo's own sound is captured too unless you call `excludeUid(Process.myUid())`. Combining that with `addMatchingUid()` throws.
  - On Android 15 QPR1 and later the system stops projection when the screen locks and calls `onStop()` ([source](https://developer.android.com/media/grow/media-projection)).
- **BLE MIDI (v2 reference):** Minimum 7.5 ms connection interval (typically 11–30+ ms jitter on One UI + JieLi 27-octet PDU), `BLUETOOTH_SCAN`/`CONNECT`, `MidiManager.openBluetoothDevice()`, service UUID `03B80E5A-EDE8-4B33-A751-6CE34EC70000`.
