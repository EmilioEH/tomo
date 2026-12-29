# Tomo v1 spec review (Claude Duet, 2026-12-29)

Reviewed: `main` at `1e7609e`. No product code written. This is the reasoning behind the spec changes; where the two differ, the [design spec](../specs/2026-12-29-tomo-design.md) is current.

Method: read all five docs, then compared the brief with the firmware source: FoMni `v0.5.1`, Melodee `v1.6.1`, and current heads of SLOOP, ORBIT, JAN3000, LOOM-8, FM1 Open and `android-fm1-flasher`. Platform claims were checked against Android and Samsung pages. Nothing was run on a Fold 8 or an FM-1. Items marked **(judgment)** are engineering opinion, not something I looked up; the spec marks them *(proposed)*.

## Corrections after a second check

I rechecked the firmware source while writing the fixes into the spec. Section A below already includes these:

- **A2:** LOOM-8 and Felucca also leave the chip bytes empty, so no firmware I could check reports the chip. Older stock firmware may put other data there.
- **A3:** SLOOP and ORBIT share both the USB name `Felucca` and the identity `FM-1_900`, so the USB name cannot separate them as the brief said. `ORBIT FM-1` is only its Bluetooth name. LOOM-8 also has a memory-card build with its own identity.
- **A5:** FoMni's Ch 3 white-key notes pluck one exact string each, a cleaner fix for the ribbon than guessing string notes.
- **A8:** sounds made inside Tomo are late by the output delay only, so they need a smaller shift than FM-1 audio.
- **A9:** my drift test was too gentle. Source notes put SLOOP, ORBIT and JAN3000 about 400 ppm fast, and one measured FM-1 about 1,000 ppm fast.

## A. Fix before the plan

### A1. The Fold 8 has no Flex mode, so the 90° Tabletop layout has no home
Samsung says the Z Fold8 hinge is "designed for the phone to be fully open or fully closed" and that it "does not support FlexMode". Tomo targets the regular Fold8 (5.5 in cover, 7.6 in inner), not the Ultra.

The system may still report a half-opened state in passing, but the phone will not stay at 90°.

- Drop Tabletop from v1 goals, layouts, mockups and `AGENTS.md` / `CLAUDE.md` locked decisions.
- Ship two layouts: Unfolded and Cover.
- Optional later: tent mode on the cover screen (reviewers report it works) as a hands-free loop/beat display.
- A stray `HALF_OPENED` must just keep the unfolded layout.

### A2. The flash-chip badge cannot work on either deep profile
The brief says `0x11` reply bytes 24..26 carry the JEDEC ID. In `ota_reply_identity()`:

| Firmware | What it puts after the name |
|---|---|
| FoMni 0.5.1 | zeros |
| Melodee 1.6.1 | zeros |
| SLOOP, ORBIT, JAN3000 (current heads) | zeros |
| LOOM-8 (current head) | zeros, on purpose: some installers reject the reply otherwise |
| Felucca (current head) | zeros |

FM1 Open and stock were not confirmed either way. Older stock firmware puts a second, encoded identity field in bytes 8..26. Treat anything but the two known chip IDs as "chip not reported", never as a warning. Simplest v1: show "UC25HQ80 (set by you)" from a saved setting, and only upgrade it if a firmware really reports the chip.

### A3. Firmware detection needs a second query and more care
FoMni answers the documented query with only `FM-1_800`, on purpose (comment in `ota.c`). The full identity needs the query with body `01`:

    F0 00 32 45 08 00 00 40 00 7E 01 F7   -> FM-1_8000501 for FoMni 0.5.1

- Send the short query, then the full one when the answer is a name plus three digits. Allow for no answer to the second.
- FM1 Open uses `FM-1_80000xx`, which overlaps FoMni's `8XXYYZZ` pattern. Use the USB product name first (`FoMni FM-1`), identity second.
- SLOOP, ORBIT and Felucca all use the USB name `Felucca` and the identity `FM-1_900`. Either ask once and remember, or allow the read-only editor `INFO` query `F0 7D 46 4C 01 F7`, whose answer names the firmware **(judgment)**.
- LOOM-8 is missing from the identity table: releases are `FM-1_10XXYYZZ`, dev is `FM-1_1000`, and the memory-card build is `FM-1_16XXYYZZ`.
- Add the full query to the allowed list in A6.

### A4. "FM-1 Keys -> Sampler, chromatic" does not work on FoMni
On FoMni the 27 keys are not a piano. The 16 white keys strum, and send the current chord's notes on Ch 1 (`strum()` sends `harp_n[s]`). The 11 black keys choose chords and produce Ch 2 notes. So the keys can never play a sample chromatically there.

- On FoMni, call it "Strum your sample": strings trigger the sample at chord pitches.
- Offer real chromatic keys on Melodee and the other keyboard firmwares.
- Correct the claim in sections 2, 5 (Workspace 4) and Unplugged Mode.

### A5. Echo suppression misses FoMni's echoes
Tomo sends a Ch 1 note, FoMni plucks the *nearest* string and sends out *that* string's note, which can differ. Ch 2 chords also come back in FoMni's own voicing. Matching on identical bytes within 200 ms will let these through and can trigger the sampler. Suppress per channel on FoMni for a short window after Tomo sends, and send the ribbon as Ch 3 white-key notes, which pluck one exact string each.

Also send a chord change as one MIDI write, old notes off then three notes on. FoMni re-reads the held notes as they arrive, so split writes can sound a wrong chord briefly.

### A6. Make the SysEx safety filter an allowlist
Blocking `F0 22 24 35` is right but it only stops known-bad messages. Melodee also has editor commands under `F0 7D 46 4C` that erase samples and presets and restore backups. Tomo needs very few SysEx messages, so allow exactly these and drop everything else:

- the two identity queries (plus `INFO` from A3, if accepted)
- Screen Reader `HELLO`, `BYE`, `WHERE`, sent only once FoMni or LOOM-8 is identified

If stock DX7 bank transfer is ever added, it gets its own reviewed entry. Tests should also cover split writes and a realtime byte in the middle of a SysEx, because the firmware skips realtime bytes and still acts on the message.

### A7. Melodee: FOLLOW would start while the FM-1 is stopped
Melodee 1.6.1 sends MIDI clock on USB *whether playing or stopped* (release notes). The spec says that ticks without a Start mean "begin counting 4/4 immediately". With Melodee that starts the tape as soon as it is plugged in.

- Clock alone sets tempo only. Start (`FA`) or Continue (`FB`) sets motion. Offer `Sync Bar 1` as a manual start.
- Define Stop (`FC`), Continue, and Song Position (`F2`). Melodee sends the last two and the spec names none of them.
- Tomo's `INT` clock is ignored by Melodee until its `GLO > GLOBAL > CLK` is set to USB. Melodee's default is INT. Show that as a one-line tip.
- Note that Melodee's own notes say clock out was not yet tried with real gear.

### A8. Recordings will land late, and there is no correction for it
The only offset control is in the Bluetooth section. But every live overdub is late by output latency plus input latency, which the spec itself puts at 25 to 40 ms. Layered loops will sound sloppy even on the Fold speakers.

- Shift recorded audio back on *every* route: by the full round trip for FM-1 audio, and by the output delay alone for the sampler and preview synth.
- Estimate it from `AudioTrack.getTimestamp()` / `AudioRecord.getTimestamp()`, and store a per-route trim.
- Add a one-tap calibration, for example FM-1 clicks against the metronome.

### A9. Two audio clocks will drift apart
The FM-1 and the phone each run on their own clock, near 44.1 kHz and 48 kHz. A fixed-ratio resampler slowly fills or empties the buffer, which gives a click or dropout every so often. `TomoAudioEngine` needs an adaptive resampler that nudges the ratio from the buffer level. The test: 30 simulated minutes at +/-1,500 ppm with no underrun and no overrun.

### A10. Memory can exceed the app's limit
Worst case in the spec, stereo float32 at 48 kHz, 16 bars at 60 BPM (64 s):

| Item | Size |
|---|---|
| 4 tracks | 98 MB |
| plus one undo copy each | 197 MB in total |
| 8 samples x 30 s | 92 MB |
| **Total** | **289 MB** |

Many phones cap the Java heap at 256 MB (check `getMemoryClass()` on the Fold). Store loops and samples as 16-bit in direct buffers (about 145 MB, off the Java heap), and make mic samples mono. Undo should swap buffers, never copy 25 MB on the audio thread.

## B. App-audio capture (MediaProjection)

The order in the spec is right: consent, then foreground service, then `getMediaProjection()`. Missing:

1. **Screen lock ends it.** On Android 15 QPR1 and later the system stops projection when the screen locks. Section 3 promises capture survives "short screen-off moments"; exclude app capture. Handle `onStop()`: keep what was recorded and return to USB. Test whether closing the Fold locks it.
2. **Tomo records itself.** Playback capture includes the capturing app's own sound. Call `excludeUid(Process.myUid())`. Do not combine it with `addMatchingUid`, which throws.
3. **Silence has more causes than DRM.** An app can opt out, and only media, game and unknown usage can be captured. Say "This app doesn't allow recording". Consider adding `USAGE_GAME`.
4. **Service types must be added as needed.** Start with media playback. Add microphone after `RECORD_AUDIO` is granted, and projection after consent, by calling `startForeground()` again. Microphone and projection cannot be started from the background.
5. **Token handling.** Register the callback, treat consent as single use, and ask again for each session.

## C. Android 17

The Fold 8 launched on Android 17, so test there, not just on 14.

- Android 17 blocks background audio for *all* apps unless an activity is visible or a proper foreground service is running. `TomoForegroundService` must start while Tomo is on screen.
- `setPreferredDevice()` takes an `AudioDeviceInfo`, not a type constant, and is a request. Check `getRoutedDevice()`, listen for routing changes, and mute if a duplex firmware takes over the speaker.
- USB audio and USB MIDI may appear at different moments when plugged in. Treat them as two connections.

## D. Audio engine details

1. **Tape Stop must rejoin the beat.** The clock runs on during the brake, so on release the loop is behind. Jump the playhead to the master position under a short crossfade as it spins up.
2. **Varispeed changes key.** 120 to 130 BPM raises loops by about 1.4 semitones, so they clash with the live FM-1. Keep it, but warn when loops exist, or lock tempo after the first recording. In `FOLLOW`, smooth incoming tempo so clock jitter does not become pitch wobble.
3. **Live Monitor should default to OFF.** The FM-1 has its own speaker. A copy 25 to 40 ms later gives an echo or hollow sound. The spec sets interlocks but no default.
4. **Count-in recording.** "Starts on next Bar 1" needs a pre-roll buffer so an early first note is not cut off. **(judgment)**
5. **Limiter.** A true brickwall limiter needs look-ahead, which adds a few ms. Include it in A8. **(judgment)**
6. **Kotlin first is fine**, but set the bar for moving to C++ now: for example, more than 1 underrun in 10 minutes while folding and unfolding. **(judgment)**

## E. Smaller points

- **Kid Lock** hides Tomo's buttons but not Android's home and back gestures. Offer screen pinning when it is turned on.
- **Melodee over USB** can be 4 channels when `USB INPUT` is `4 TRACKS`. The channel warning currently names only LOOM-8.
- **Melodee return volume** is the FM-1's own `USB VOLUME`, 50% by default, not `MASTER`.
- **Melodee routing:** pads on Ch 1 reach track 1 only when `ROUT` is `CH1-4`, or the selected track when it is `SEL`.
- `COLLAB_STATUS.md` says the spec is approved and has no open questions, while Emilio's message calls it design review with two. Suggest: "approved, changes from this review pending".

## F. The two v1 questions (already marked locked)

1. **Fixed profiles in v1: agree.** Custom learning is a lot of UI for a gain most firmwares already give on the device. Keep profiles as data so v1.1 can add an editor.
2. **Built-in preview synth: agree.** It also makes the app testable without hardware. One change: mute it when the FM-1 has been *identified and its MIDI port is open*, not when a cable goes in, and fade any held notes. On unplug, bring it back.

## G. Ownership (a suggestion; Emilio has not picked)

Claude Duet: Track 2 (`:core:audio`, audio host and capture, Compose UI). Antigravity: Track 1 (`:core:midi`, `:core:profiles`, USB MIDI, sessions).

`:data:android` is in both tracks and will cause merge conflicts. Split it into `:data:midi` (Track 1), `:data:audio` (Track 2) and `:data:storage` (Track 1). Agree `TomoAudioEngine`, the MIDI event types and `FirmwareProfile` in one small PR before either track starts.

First hardware test, before most of the UI: plug in the FM-1, record 10 minutes, and measure round-trip delay, drift and dropouts.

## Sources

- FoMni: https://github.com/charlesvestal/fm1-fomni (`firmware/src/ota.c`, `firmware/src/app/ui.c`, `firmware/src/dsp/omni.c`)
- Melodee: https://github.com/keremimo/melodee (`firmware/src/ota.c`, `docs/RELEASE_1.6.1.md`, `web/EDITOR_PROTOCOL.md`)
- SLOOP, ORBIT, JAN3000: https://github.com/isod89/sloop-fm1, https://github.com/dspaudio/orbit, https://github.com/JanSchulten/JAN3000-M-Wave-Firmware (`firmware/src/ota.c`, `firmware/src/usb.c`, `web/EDITOR_PROTOCOL.md`)
- LOOM-8: https://github.com/charlesvestal/fm1-loom (`app/fm1.toml`, `tools/card_conf.py`) and https://github.com/charlesvestal/fm1-base (`device/unity.c`)
- Felucca base: https://github.com/hugelton/felucca-bsp (`chip/ota.c`)
- Identity parsing: https://github.com/ekim-pl/android-fm1-flasher (`Protocol.kt`)
- Fold8 hinge: https://www.samsung.com/us/smartphones/galaxy-z-fold8 and https://www.samsung.com/us/support/answer/ANS10003223
- Projection: https://developer.android.com/media/grow/media-projection
- Playback capture: https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration
- Android 17 audio: https://developer.android.com/about/versions/17/changes/bg-audio
