# Tomo v1 build plan

> **For agentic workers:** this file holds what both builders share. Your tasks are in your own file: [Antigravity](2026-12-29-tasks-antigravity.md) (A1 to A15) or [Claude Duet](2026-12-29-tasks-claude.md) (C1 to C25). Tick the boxes there, in the pull request that does the task. If you have the superpowers skills, use superpowers:executing-plans.

**Goal:** an offline Android app for the Galaxy Z Fold 8 that plays, loops, samples and explains the M-VAVE FM-1, and still makes music with no FM-1 plugged in.

**Architecture:** two builders work side by side behind one small shared module, `:core:contracts`. Antigravity builds everything that talks to the FM-1, plus saving. Claude Duet builds the sound and all the screens. Each side works against a stand-in for the other until a stage brings them together.

**Tech stack:** Kotlin, Jetpack Compose, Material 3 Adaptive, coroutines, kotlinx.serialization, Gradle, GitHub Actions.

**Spec:** [`docs/specs/2026-12-29-tomo-design.md`](../specs/2026-12-29-tomo-design.md). **Protocol facts:** [`docs/research/fm1-technical-brief.md`](../research/fm1-technical-brief.md). Read both before a task; this plan points to them and does not repeat them.

**Not proven yet:** nothing in the spec, the brief or this plan has run on a real Fold 8 or FM-1. Stage 1 exists to fix that.

---

## 1. The stages

Each stage ends with an app Emilio can install. He tries it, says what is off, and nothing from the next stage goes into the app until his yes. Every stage has something to try with no FM-1 plugged in.

| Stage | What he can do after it | Antigravity | Claude Duet |
|---|---|---|---|
| **1. Check the cable** | Press one button and see whether his Fold and FM-1 hear each other | A1, A2, A3 | C1, C2, C3, C4 |
| **2. Play** | Tap chords, strings and drums. The phone makes the sound, or the FM-1 does when plugged in | A4, A5, A6 | C5, C6, C7, C8 |
| **3. Loop** | Record four layers that stay on the beat, then save the jam and open it again | A7, A8 | C9 to C13 |
| **4. Shape the sound** | Add echo and reverb, sample his voice, share the result as a WAV | A9, A10 | C14 to C18 |
| **5. Use the FM-1's own keys and knobs** | See what every knob does, and play his samples from the FM-1's keys | A11 to A14 | C19 to C23 |
| **6. Finish** | Use the final look, and get version 1.0 | A15 | C24, C25 |

### What Emilio checks at the end of each stage

**Stage 1: Check the cable**
- [ ] No FM-1: press **Check phone sound**. Tomo clicks and listens for itself. Fold and unfold while the 10-minute tone plays. Did it ever crackle or stop?
- [ ] FM-1 plugged in, with whichever firmware is on it now: press **Check FM-1**. Does Tomo name the right firmware? Does the FM-1 play the test notes?
- [ ] Does Tomo's sound still come from the phone, not the FM-1?
- [ ] Press **Share results** and paste them to either builder.

**Stage 2: Play**
- [ ] No FM-1: tap C, then G, then Am, and slide along the strings. Any wrong or stuck notes?
- [ ] Plug in the FM-1 while holding a chord. The phone sound should fade and the FM-1 take over. Unplug it, and the phone sound comes back.
- [ ] Turn on Kid Lock and mash the screen with ten fingers. Can you leave it by accident?

**Stage 3: Loop**
- [ ] No FM-1: record drums, then a chord, then strings on top. Does each layer land on the beat?
- [ ] Record the FM-1 on one track and the phone on another. Do they line up?
- [ ] Hold **Tape Stop**, then let go. Does it come back on the beat?
- [ ] Save, close Tomo, open it again and load the jam.

**Stage 4: Shape the sound**
- [ ] Record your voice, then play it as a tune on the on-screen keys.
- [ ] Try all five presets. Does any one jump in volume?
- [ ] Share a WAV and play it in another app.

**Stage 5: Use the FM-1's own keys and knobs**
- [ ] On the `FM-1` page, turn knobs and change pages on the FM-1. Does the picture match?
- [ ] Play a sample from the FM-1's keys (FoMni-1 strums it, keyboard firmwares play it as notes).
- [ ] Press Play on the FM-1 in `FOLLOW`. Does the tape start with it?
- [ ] No FM-1: record another app's sound into a sample slot.

**Stage 6: Finish**
- [ ] Jam for 20 minutes, folded and unfolded. Anything rough?
- [ ] Say yes to releasing 1.0.

### What Stage 1 decides

Results go into `docs/hardware/fold8-results.md`: numbers and firmware only, nothing personal.

| If Stage 1 shows | Then |
|---|---|
| FM-1 MIDI or FM-1 audio does not show up through Android's normal APIs | Stop FM-1 work and tell Emilio. The rest carries on without the FM-1. Never fall back to raw `UsbManager`. |
| More than 1 dropout in 10 minutes while folding and unfolding | Do C25 (C++/Oboe) straight after C5, before the looper. |
| The same delay check varies by more than 5 ms between runs | Do not trust Android's estimate. The tap-along calibration in C11 becomes part of first-time setup. |
| The FM-1's clock is more than 1,500 ppm off | Widen the resampler range and its test in C9 first. |
| The identity matches nothing in the brief | Add it to the brief and A4. Until then Tomo asks once and remembers. |

---

## 2. Who owns what

**No longer in force.** Emilio stopped using Antigravity on 2026-12-30, so every folder is Claude Duet's, and the rules for pull requests are those in [`AGENTS.md`](../../AGENTS.md). What follows, up to Section 3, is how the work was split until then.

| Folder | Owner | Holds |
|---|---|---|
| `core/midi/` | Antigravity | Messages, allowlist gate, echo rules, clock in and out, identity, Screen Reader |
| `core/profiles/` | Antigravity | One profile per firmware, plus how each play gesture becomes MIDI |
| `data/midi/` | Antigravity | `UsbMidiTransport`, the real `Fm1Link` and `MidiCheck` |
| `data/storage/` | Antigravity | Sessions, settings, WAV export |
| `core/audio/` | Claude Duet | `TomoAudioEngine` and everything that makes or changes sound |
| `data/audio/` | Claude Duet | Android audio in and out, app-audio capture, file decoding, `TomoForegroundService` |
| `app/` | Claude Duet | All screens, wiring, app manifest |
| `core/contracts/` | Shared | The types in Section 3 |
| `core/fakes/` | Shared | Stand-ins for both sides |
| Root Gradle files, `gradle/`, `.github/`, `scripts/` | Antigravity | Project skeleton, build, checks, signing |
| `docs/COLLAB_STATUS.md` | Both | Edit only your own rows and your own log |

**Why `:core:contracts` is new.** The spec put the shared types inside `:core:midi`, `:core:profiles` and `:core:audio`. One extra module means neither side has to build, or wait for, the other's code. `:core:contracts` and `:core:fakes` are pure Kotlin like the rest of `:core`.

```text
app ──> data:midi ───> core:midi ──> core:profiles ──┐
 ├────> data:storage ────────────────────────────────┼──> core:contracts
 ├────> data:audio ──> core:audio ───────────────────┘
 └────> core:contracts            (core:fakes: tests and debug builds only)
```

`core:audio` and `core:midi` never depend on each other. `app` joins them.

### Working without waiting

1. **A1 first** (skeleton), **then C1** (contracts and fakes). After C1 merges, neither side waits for the other inside a stage.
2. Claude Duet builds screens and sound against `FakeFm1Link`, `InMemorySessionStore` and `InMemorySettingsStore`.
3. Antigravity builds against `TonePcmSource` (a known tone, for saving and export) and `RecordingKeyListener` (keeps what the link reported).
4. A fake may not do anything the real thing cannot. Whoever changes a behavior updates its fake in the same pull request.
5. **Joining up is Claude Duet's last task in each stage**, because it happens in `app/`. Antigravity's modules each offer one function to call: `createFm1Link(...)`, `createMidiCheck(...)`, `createStorage(...)`.
6. If a stage's joining up waits on one side, the other may start its next-stage tasks in its own folders.

### Pull requests and merging

- One task, one branch, one pull request: `antigravity/a5-fm1-link`, `claude/c10-looper`.
- Each builder merges its **own** pull request once checks are green, if it touches only folders it owns, plus its own task list, its own status rows and log, and matching fakes.
- **The other builder reviews first** when a pull request touches `core/contracts/`, `AGENTS.md`, the SysEx allowlist or this plan.
- **Emilio's yes is needed** to join the next stage into the app, to release, to change a locked decision, and for any new SysEx message.
- Test builds are GitHub pre-releases named `stage-1-build-12`. The repo is public, so anyone can download them.
- Update your rows in `docs/COLLAB_STATUS.md` when you start and finish a task.

---

## 3. The shared contracts

C1 puts these in `core/contracts/src/main/kotlin/com/emilioeh/tomo/contracts/`, one file per heading. This sketch compiled with Kotlin 2.5.0 and Gradle 9.6.0 on 2026-12-29. Names and types are fixed here; a later change is its own small pull request that the other builder reviews.

Every value called `nanos` is `System.nanoTime()`. MIDI channels are 1 to 16. Music is 4/4. Audio is 48 kHz.

**`Time.kt`**

```kotlin
/** [barOneNanos] is a moment when a Bar 1 Beat 1 is HEARD, so output delay is already in it. */
data class BeatClock(val running: Boolean, val bpm: Double, val barOneNanos: Long)
```

**`Play.kt`**: what a touch means. The screens never build MIDI.

```kotlin
enum class ChordQuality { MAJOR, MINOR, SEVENTH, MINOR_SEVENTH }
data class Chord(val root: Int, val quality: ChordQuality) // root 0 = C .. 11 = B
enum class DrumVoice(val note: Int) { KICK(36), SNARE(38), CLOSED_HAT(42), CLAP(39) }

sealed interface PlayGesture {
    data class PlayChord(val chord: Chord?, val velocity: Int = 100) : PlayGesture // null lets go
    data class Strum(val zone: Int, val velocity: Int = 100) : PlayGesture         // zone 0..15
    data class Pad(val note: Int, val velocity: Int) : PlayGesture                 // velocity 0 lets go
    data class Drum(val voice: DrumVoice, val velocity: Int = 100) : PlayGesture
    data class Throw(val note: Int, val on: Boolean) : PlayGesture                 // LOOM-8, 72..95
    data class Scene(val index: Int) : PlayGesture                                 // LOOM-8, 0..7
    data class Rhythm(val playing: Boolean) : PlayGesture
    data class Knob(val knobId: String, val position: Float) : PlayGesture         // position 0..1
    data class KeyLight(val key: Int, val on: Boolean) : PlayGesture               // Stock V16, 0..26
    data object LetGoOfEverything : PlayGesture
}

/** The FM-1 link and the built-in preview synth both implement this. */
interface PlayTarget {
    /** Any thread, never blocks. False when this target cannot do the gesture. */
    fun perform(gesture: PlayGesture): Boolean
}
```

**`Firmware.kt`**

```kotlin
enum class FirmwareId { FOMNI, MELODEE, SLOOP, ORBIT, FELUCCA, LOOM8, JAN3000, STOCK_V15, STOCK_V16, FM1_OPEN, UNKNOWN }
enum class KeyStyle { PIANO, STRUM }
enum class PlaySurface { CHORDS_AND_RIBBON, SCALE_AND_DRUMS, THROWS_AND_SCENES }
enum class ChipSource { SET_BY_YOU, REPORTED }

data class KnobSpec(val id: String, val page: String, val slot: Int, val label: String, val live: Boolean)
data class ButtonSpec(val printed: String, val role: String)

data class FirmwareProfile(
    val id: FirmwareId,
    val displayName: String,
    val keyStyle: KeyStyle,
    val playSurface: PlaySurface,
    val pages: List<String>,
    val knobs: List<KnobSpec>,       // live = false: shown, but Tomo cannot turn it (FoMni-1)
    val buttons: List<ButtonSpec>,
    val whiteKeyLabels: List<String>, // 16
    val blackKeyLabels: List<String>, // 11
    val hasScreenReader: Boolean,
    val canPlayPhoneAudio: Boolean,  // duplex: Melodee, Stock V16, FM1 Open
    val hasKeyLights: Boolean,
    val tips: Map<String, String>,   // tip id to one plain line
)
```

**`Fm1Link.kt`**

```kotlin
sealed interface LinkState {
    data object Unplugged : LinkState
    data class Connecting(val usbName: String) : LinkState
    data class AskWhichFirmware(val usbName: String, val choices: List<FirmwareId>) : LinkState
    data class Ready(
        val profile: FirmwareProfile,
        val version: String?,
        val chip: String,
        val chipSource: ChipSource,
    ) : LinkState
    data class Failed(val plainReason: String) : LinkState
}

data class Fm1Readout(val text: String = "", val chord: String? = null, val lastIn: String = "", val lastOut: String = "")

/** Called on the MIDI thread, after echo suppression. Must not block. */
interface Fm1KeyListener {
    fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) // velocity 0 = let go
    fun onReleaseAll()                                              // unplugged, or messages were lost
}

interface Fm1Link : PlayTarget {
    val state: StateFlow<LinkState>
    val readout: StateFlow<Fm1Readout>
    val externalClock: StateFlow<BeatClock?> // the FM-1's clock, smoothed, for FOLLOW
    var keyListener: Fm1KeyListener?
    fun start()
    fun stop()
    fun chooseFirmware(id: FirmwareId)
    fun driveClock(clock: BeatClock?)        // INT: Tomo leads. null stops sending clock.
}

data class MidiCheckReport(
    val usbName: String?,
    val shortIdentity: String?,
    val fullIdentity: String?,
    val portOpenMs: Long?,
    val clockSendJitterMsP95: Double?,
    val notes: List<String>,
)

interface MidiCheck {
    suspend fun run(): MidiCheckReport
    fun playTestNote(atNanos: Long): Boolean // Ch 1, note 60, velocity 100, let go after 100 ms
}
```

**`Storage.kt`**

```kotlin
/** 16-bit, 48 kHz, interleaved. Must not change while someone is reading it. */
interface PcmSource {
    val channels: Int
    val frames: Int
    fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int
}

@Serializable data class TrackDoc(val index: Int, val pcm: String?, val bars: Int, val recordedBpm: Double, val volume: Float, val muted: Boolean)
@Serializable enum class SampleMode { ONE_SHOT, LOOP, GATE }
@Serializable data class SampleDoc(val slot: Int, val name: String, val pcm: String, val startFrame: Int, val endFrame: Int, val mode: SampleMode, val reversed: Boolean, val normalized: Boolean)
@Serializable data class SessionDoc(
    val schemaVersion: Int = 1,
    val id: String,
    val name: String,
    val savedAtEpochMs: Long,
    val bpm: Double,
    val loopBars: Int,
    val tracks: List<TrackDoc>,
    val samples: List<SampleDoc>,
    val fx: Map<String, Float>,
)
data class SessionSummary(val id: String, val name: String, val savedAtEpochMs: Long)
class LoadedSession(val doc: SessionDoc, val pcm: Map<String, PcmSource>)

interface SessionStore {
    val sessions: Flow<List<SessionSummary>>
    suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit>
    suspend fun load(id: String): Result<LoadedSession>
    suspend fun delete(id: String): Result<Unit>
}

data class ExportedWav(val contentUri: String, val fileName: String)
interface WavExporter {
    suspend fun export(title: String, mix: PcmSource): Result<ExportedWav>
}

@Serializable enum class OutputRoute { SPEAKER, FM1_RETURN, BLUETOOTH, OTHER }
@Serializable data class XyPreset(val name: String, val xKnobId: String, val yKnobId: String)
@Serializable data class TomoSettings(
    val flashChip: String = "UC25HQ80",
    val firmwareByUsbName: Map<String, String> = emptyMap(), // FirmwareId names
    val delayTrimMs: Map<OutputRoute, Int> = emptyMap(),
    val xyPresets: Map<String, List<XyPreset>> = emptyMap(), // by FirmwareId name
    val sampleKeysChannel: Int = 1,
    val previewSound: String = "SOFT_PIANO", // a SoundCharacter name from :core:audio
)
interface SettingsStore {
    val settings: Flow<TomoSettings>
    suspend fun update(change: (TomoSettings) -> TomoSettings)
}
```

`TomoAudioEngine` stays in `:core:audio`, because only Claude Duet's modules call it. Its shape is in C5.

**How the two sides meet, in one example.** Emilio taps **Am** on the `Play` page:
1. The screen makes `PlayChord(Chord(9, MINOR))`. It knows nothing about MIDI.
2. `app` sends it to `Fm1Link` when the state is `Ready`, and otherwise to the preview synth in the engine.
3. On FoMni-1, the link turns it into one Channel 2 write: old notes off, then A, C and E on.

**Clocks.** `barOneNanos` is when the beat is *heard*. So the MIDI clock needs no idea of audio delay, and an FM-1 rhythm lines up with the phone's speaker. The engine republishes its `BeatClock` at least every 500 ms while running, because the audio clock and `nanoTime` slowly drift apart. `FOLLOW` uses the same type in the other direction.

---

## 4. Rules for every task

From [`AGENTS.md`](../../AGENTS.md) and the spec. A task that breaks one is not done.

- **Platform:** `minSdk 34`, `targetSdk 35`, `compileSdk 36`, Java 21. Application ID and base package `com.emilioeh.tomo`, permanent from the first build.
- **Never flash:** no firmware, OTA or UBOOT messages, ever.
- **SysEx goes through one gate.** Only A2's `OutboundGate` can create a `GatedMessage`, and the transport accepts nothing else. The list is in the spec, Section 3.
- **MIDI and USB audio only through `MidiManager`, `AudioRecord` and `AudioTrack`.** Never raw `UsbManager`.
- **Offline:** no `INTERNET` permission, including from a library. No accounts, no telemetry.
- **`:core:*` is pure Kotlin.** No `android.*` imports.
- **The audio thread allocates nothing** inside `renderBlock()`, takes no locks and does no file work.
- **Loops and samples are 16-bit in direct buffers**, off the Java heap.
- **Tomo's sound starts on the phone speaker. `Live FM-1 Monitor` starts off.**
- **Two layouts:** Unfolded and Cover Screen. `HALF_OPENED` keeps Unfolded.
- **Plain words on screen.** No synth jargon on `Play`, `Tape` or `FX & Sample`.
- **Public repo:** no personal details, real recordings, keys or passwords in code, tests or docs.

`scripts/check-guards.sh` (A1) enforces the ones a script can check.

### How each task runs

1. Branch from the latest `main`.
2. Write the tests the task lists. Run them and see them fail.
3. Write the code. Run them and see them pass.
4. Run `./gradlew -Ptomo.coreOnly=true test`, then let GitHub Actions run the full `./gradlew check` and `scripts/check-guards.sh`.
5. Tick the task, update your rows in `docs/COLLAB_STATUS.md`, open the pull request with the test output.

Claude Duet's cloud workspace could not reach Google's Android downloads on 2026-12-29, so it can only build `:core:*` itself. GitHub Actions builds and tests the Android modules for it. That is why A1 has to deliver both the `coreOnly` switch and the Actions build.

---

## 5. Problems the spec does not mention

Each has a test in the task named.

1. **The cable comes out in the middle of a chord or a recording.** Notes stop. The recording keeps what it has, fills the rest with silence and stays in time. (A5, C10)
2. **He says no to the microphone permission.** Android asks for it for FM-1 audio too. Pads still play the FM-1 and the phone sound still records. One line says what is missing. (C2)
3. **A call or alarm takes over the sound.** The tape stops and keeps what was recorded. It starts again only when he taps. (C2, C10)
4. **The phone is full, or Tomo is closed while saving.** The older saved jam is untouched, and Tomo says so plainly. (A8, A9)
5. **Tomo is closed with loops he never saved.** The next start offers "Your last jam". (A8, C13)

---

## 6. Small changes to the spec

Made while planning, and written into the spec in the same pull request:

- **`:core:contracts` and `:core:fakes`** are added (Section 2 above).
- **The delay trim runs from `-80` to `+80 ms`**, on top of the measured delay. The measurement can be too long as well as too short, so a trim that only adds cannot fix both.
- **Unfolded means 600 dp or wider**, not Material's `Expanded` class (840 dp and up). A 7.6-inch screen may report `Medium`. Stage 1 records the real numbers.
- **The FM-1's `INFO` question is not in the first allowlist.** Asking Emilio once works for SLOOP and ORBIT from day one. A13 adds `INFO` later, on his yes, if the firmware source shows it only reads.
- **"Your last jam"** (Section 5, point 5) is new.

---

## 7. What needs Emilio

| When | What | Suggested |
|---|---|---|
| Now | Yes to this plan. Merging the pull request is that yes. It opens app code for Stage 1 and lets each builder merge its own small, tested changes (Section 2). | Yes |
| Stage 1 | One permanent signing key for the app. A1 makes it; he keeps a private copy. Without the same key, an update cannot install over the old app, and removing the app deletes saved jams. | Set it up before the first build |
| Before Stage 2 | Which firmware to polish first. Both main ones get built, but only one can be on the FM-1 at a time. Tomo never flashes it. | Whichever is on it now |
| Any time | The final pictures of the screens. Until he approves them, screens use plain Material 3 through one theme file, so no task waits (C24). | |
| Every stage | Try the build and say yes or what is off. | |
