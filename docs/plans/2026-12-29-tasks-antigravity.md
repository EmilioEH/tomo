# Antigravity's tasks (A1 to A15)

Everything that talks to the FM-1, plus saving. Read the [shared plan](2026-12-29-tomo-build-plan.md) first: Section 3 has the types, Section 4 the rules and how each task runs. "Brief" below means [`fm1-technical-brief.md`](../research/fm1-technical-brief.md).

Pure Kotlin paths are short for `core/<module>/src/main/kotlin/com/emilioeh/tomo/<module>/`, tests for the matching `src/test` folder. Android modules follow the same pattern under `data/<module>/`.

---

## Stage 1: Check the cable

### A1. Project skeleton, checks and signed test builds

**Blocks everything, so it goes first. Starts only after Emilio's yes to the plan.**

**Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, Gradle wrapper, a `build.gradle.kts` for each module in the ownership table, `.github/workflows/check.yml`, `.github/workflows/test-build.yml`, `scripts/check-guards.sh`, a one-line `MainActivity` and the app manifest (handed to Claude Duet when this merges).

**Decisions:**
- Declare all nine modules and every dependency in the plan's diagram now, so nobody edits root files later. Android library manifests start empty; each owner adds their own permissions.
- Start from versions checked on 2026-12-29: Gradle 9.6.0, Android Gradle plugin 9.5.0 (needs Gradle 9.6.0 or newer and JDK 17 or newer), Kotlin 2.5.0, coroutines 1.11.0, serialization 1.13.0, Robolectric 4.18.1, Roborazzi 1.84.0. This exact set has not been built together: if the Android plugin and Kotlin disagree, use the Kotlin version the plugin ships with.
- `compileSdk` stays 36. Compose 1.12 needs 37; the Compose release notes say 1.13 dropped that. Pick the newest stable Compose BOM that builds with 36. If a library insists on 37, step that library back.
- JUnit 4 with `kotlin.test` in every module.
- `-Ptomo.coreOnly=true` includes only `:core:*` and must work when Google's Maven is unreachable. So the root build file may not load the Android plugin.
- `versionCode` is the Actions run number. Test builds are GitHub pre-releases `stage-<n>-build-<run>` with one APK, started by hand from Actions.
- **Signing:** one permanent key from the first build. Make it outside the repo, store it in Actions secrets `TOMO_KEYSTORE_BASE64`, `TOMO_KEYSTORE_PASSWORD`, `TOMO_KEY_ALIAS`, `TOMO_KEY_PASSWORD`, and give Emilio a private copy. If your GitHub login cannot add secrets, tell him the four names to add under the repo's Settings. Never commit it, cache it or print it in a log. With a secret missing, the test build fails instead of using a debug key.
- `check-guards.sh` fails when: the merged release manifest has `INTERNET`; any source has `UsbManager`; `MidiInputPort` appears outside `data/midi`; `core/` imports `android.`; a `*.jks` or `*.keystore` file is tracked.

**Tests and checks:**
- [x] `./gradlew -Ptomo.coreOnly=true test` passes with `dl.google.com` and `maven.google.com` blocked.
- [x] `./gradlew check` passes in Actions on a pull request.
- [x] Break each guard once on a scratch branch. Each one fails with a message naming the file. Paste the output in the pull request.
- [x] Two test builds in a row have the same certificate: `apksigner verify --print-certs`. The second installs over the first. *(Certificate digest + `versionCode` 1→2 verified via `apksigner`/`aapt2`; on-device install awaits Fold 8.)*
- [x] Merge, then tell Claude Duet in the log that C1 can start.

### A2. MIDI messages and the SysEx gate

**Files:** `core/midi/`: `MidiParser.kt`, `OutboundGate.kt`, `Inbox.kt`, and a test for each.

**Produces** (used by A3, A5, A7, A11):
```kotlin
class GatedMessage internal constructor(internal val bytes: ByteArray) { fun copyBytes(): ByteArray }
class OutboundGate {
    var screenReaderAllowed: Boolean                 // true only once FoMni-1 or LOOM-8 is Ready
    fun admit(bytes: ByteArray): GatedMessage?       // null = dropped
}
class MidiParser(private val sink: MidiSink) { fun feed(bytes: ByteArray, offset: Int, count: Int, nanos: Long) }
interface MidiSink {
    fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) // data2 is -1 when there is none
    fun onSysEx(bytes: ByteArray, nanos: Long)
    fun onLost(nanos: Long)
}
class Inbox(capacityMessages: Int = 1024)            // one writer, one reader; overflow inserts one "lost" marker
```
The first allowlist is the spec's table **without** `INFO`.

**Tests:**
- [x] `gate_admits_both_identity_queries`: the exact bytes in the brief, Section 2.
- [x] `gate_admits_screen_reader_only_when_allowed`: `F0 7D 53 52 01 01 F7` is dropped before `screenReaderAllowed`, admitted after.
- [x] `gate_drops_update_commands`: `F0 22 24 35 7F F7`, `F0 22 24 35 7D F7`.
- [x] `gate_drops_editor_commands`: every `F0 7D 46 4C xx F7` for `xx` in `00..7F`, `INFO` included.
- [x] `gate_drops_split_sysex`: `F0 22 24` then `35 7F F7` in two calls. Both dropped, and so is any call that starts with a data byte or has `F0` without `F7`.
- [x] `gate_drops_sysex_with_realtime_inside`: `F0 22 F8 24 35 7F F7`, and an allowed query with `F8` inside it.
- [x] `gate_drops_whole_call_when_one_part_is_bad`: a note-on followed by a blocked SysEx.
- [x] `gate_admits_notes_cc_program_and_realtime`, including several messages in one call.
- [x] `gate_random_bytes_never_leak`: 1,000,000 seeded random arrays. No admitted array holds a SysEx outside the list.
- [x] `parser_handles_running_status_split_messages_and_realtime_inside_sysex`.
- [x] `inbox_overflow_marks_loss_and_never_joins_a_cut_sysex`.

### A3. USB link and the "Check FM-1" probe

**Files:** `core/midi/Identity.kt` and test; `data/midi/`: `UsbMidiTransport.kt`, `RealMidiCheck.kt`, `Factories.kt`; `docs/hardware/README.md`.

**Consumes:** A2; `MidiCheck`, `MidiCheckReport` from the contracts.

**Produces:**
```kotlin
interface MidiTransport {
    val connected: StateFlow<UsbMidiDevice?>          // data class UsbMidiDevice(val productName: String)
    fun send(message: GatedMessage, atNanos: Long = 0): Boolean  // 0 = now
    var sink: MidiSink?
}
sealed interface IdentityAnswer { data class Name(val text: String, val chip: Int?); data object NotIdentity }
fun parseIdentityReply(sysEx: ByteArray): IdentityAnswer
fun createMidiCheck(context: Context): MidiCheck
```

**Decisions:** `getDevicesForTransport(TRANSPORT_MIDI_BYTE_STREAM)` plus `DeviceCallback`, filtered to `TYPE_USB`. One worker thread. Android source has a scheduler for timestamped MIDI sends; this task measures whether it holds up on the Fold. Copy the reply layout from the brief's reference, `Protocol.kt`.

**Tests:**
- [x] `short_answer_with_three_digits_asks_for_full`: `FM-1_800` sends the full query. `FM-1_91061` does not.
- [x] `silence_after_full_query_keeps_short_answer` after 500 ms.
- [x] `chip_bytes`: `B3 60 14` and `85 60 14` are reported. `00 00 00` and `12 34 56` give `null`.
- [x] `reply_cut_short_or_not_identity_gives_NotIdentity`.
- [x] `RealMidiCheck` against a scripted transport: unplugged, no answer, and a full FoMni-1 answer each fill in the report.
- [x] `docs/hardware/README.md` says how to read a shared result and what may go in the public repo.
- [ ] **Real check (Emilio):** the FM-1 is named, test notes sound, and `clockSendJitterMsP95` is filled in. Save the real reply bytes as a test file.

---

## Stage 2: Play

### A4. Firmware profiles

**Files:** `core/profiles/`: `Profiles.kt`, one file per firmware, `FirmwareFinder.kt`, `GestureMidi.kt`, and tests.

**Produces:**
```kotlin
object Profiles { fun of(id: FirmwareId): FirmwareProfile }
sealed interface Match { data class Found(val id: FirmwareId, val version: String?); data class Ask(val choices: List<FirmwareId>) }
fun findFirmware(usbName: String, shortIdentity: String?, fullIdentity: String?, remembered: FirmwareId?): Match
interface GestureMidi { fun write(gesture: PlayGesture, out: MidiWrites): Boolean }  // false = this firmware cannot do it
interface MidiWrites { fun now(bytes: ByteArray); fun after(ms: Long, bytes: ByteArray) }
fun gestureMidiFor(id: FirmwareId): GestureMidi
```
FoMni-1 and Melodee are complete here. The others get their name, key style, play surface, page and button labels, and tips; A10 and A13 add their knobs and special gestures.

**Tests** (facts from the brief, Sections 2 and 4):
- [x] `usb_name_wins`: `FoMni FM-1` with `FM-1_8000100` is FoMni-1. An unknown name with `FM-1_8000014` is FM1 Open.
- [x] `versions`: `FM-1_8000501` is `0.5.1`; `FM-1_91061` is `1.6.1`.
- [x] `same_looking_firmwares_ask`: `Felucca` with `FM-1_900` asks SLOOP, ORBIT or Felucca, and does not ask when one is remembered.
- [x] `fomni_chord_is_one_write`: C to Am sends one array, `81 30 00 81 34 00 81 37 00 91 39 64 91 3C 64 91 40 64`.
- [x] `fomni_strum_uses_exact_strings`: zones 0, 5 and 15 send Channel 3 notes 53, 62 and 79, each with its note-off 30 ms later.
- [x] `fomni_has_no_knob_control`: every `KnobSpec.live` is false, and `Knob` returns false.
- [x] `fomni_rhythm`: play is `FA`, stop is `FC`. Check in FoMni's source whether it also needs ticks. If it does, `Rhythm` waits for A7.
- [x] `melodee_pads_and_drums`: `Pad(60,100)` is `90 3C 64`; `Drum(SNARE)` is `99 26 64` with a note-off.
- [x] `melodee_tips`: `ROUT`, `CLK` and `USB VOLUME` each have a one-line tip.
- [x] `every_firmware_is_complete`: 16 white and 11 black key labels, 4 knobs per page, no empty text.

### A5. The real FM-1 link

**Files:** `core/midi/`: `EchoFilter.kt`, `HeldNotes.kt`, `Fm1LinkCore.kt`; `data/midi/RealFm1Link.kt`; tests.

**Consumes:** A2 to A4, `SettingsStore`. **Produces:** `fun createFm1Link(context: Context, settings: SettingsStore): Fm1Link`, with a `Fm1LinkCore` that runs on the JVM against a scripted transport.

**Tests:**
- [x] `ready_only_after_identity_and_open_port`: states go `Unplugged`, `Connecting`, `Ready`. A cable alone never gives `Ready`.
- [x] `ask_then_remember`: `chooseFirmware(SLOOP)` gives `Ready`, is saved by USB name, and the next plug-in does not ask.
- [x] `chip_badge`: no chip in the reply gives the saved setting with `SET_BY_YOU`.
- [x] `plain_echo_dropped_within_200ms`, and the same message at 201 ms gets through.
- [x] `fomni_echo_windows`: after a strum, Channel 1 note-ons are ignored for 200 ms; after a chord, Channel 2 note-ons. Channel 10 is never ignored. A note-off with no sounding note is ignored.
- [x] `unplug_mid_chord`: the listener gets one `onReleaseAll`, and plugging in again starts with nothing held.
- [x] `lost_messages_release_all`.
- [x] `let_go_of_everything` sends a note-off for each held note, then CC 123 except on FoMni-1, which takes no CC.
- [x] `perform_from_many_threads`: 8 threads, 10,000 gestures, no lost note-off.
- [ ] **Real check (Emilio):** the Stage 2 list. Tune the 200 ms and 30 ms values here and note them in the brief.

### A6. Settings

**Files:** `data/storage/`: `RealSettingsStore.kt`, `Factories.kt`; test.
**Produces:** `fun createStorage(context: Context): TomoStorage`, where `TomoStorage` holds `settings`, `sessions` and `exporter`. Sessions and exporter return a failed `Result` until A8 and A9.

**Tests:**
- [x] `defaults_when_empty`: equals `TomoSettings()`.
- [x] `survives_restart`, `damaged_file_gives_defaults_and_keeps_a_copy`, `two_updates_at_once_both_land`.
- [x] `trim_is_clamped` to `-80..80`.

---

## Stage 3: Loop

### A7. Tomo leads the clock

**Files:** `core/midi/ClockSender.kt`, test; joined into `Fm1LinkCore`.

**Decisions:** a tick is due at `barOneNanos + k * 60e9 / (bpm * 24)`. Send up to 50 ms ahead with timestamps. If a new `BeatClock` moves the next tick by less than 5 ms, slide over one beat; if more, jump.

**Tests** (fake time, 120 BPM):
- [x] `ticks_are_even`: 20.833 ms apart, and 48,000 ticks later the error is under 1 microsecond.
- [x] `start_lands_on_bar_one`: `FA` goes out just before the `F8` at `barOneNanos`. If that is in the past, both wait for the next bar line.
- [x] `stop_sends_FC_and_ends_ticks`, `null_stops_and_sends_FC`.
- [x] `tempo_change_keeps_beat`: 120 to 130 BPM gives no double or missing tick.
- [x] `plug_in_while_playing_joins_on_the_next_bar`.
- [x] `incoming_clock_ignored_while_leading`.
- [ ] **Real check (Emilio):** FoMni-1's rhythm, or Melodee with `CLK` on `USB`, stays with Tomo's metronome for 5 minutes.

### A8. Saving jams

**Files:** `data/storage/`: `RealSessionStore.kt`, `WavFile.kt`; tests.

**Decisions:** `filesDir/sessions/<id>/session.json` plus 16-bit WAVs. Write to a temporary folder beside it, then swap; at start, finish or undo a half-done swap. Read and write in blocks, never a whole track on the heap. `load` returns direct buffers. The ID `last-jam` is reserved: `load` finds it, and `sessions` leaves it out.

**Tests** (with `TonePcmSource`):
- [x] `save_then_load_is_identical`: 4 tracks and 8 samples, every sample value equal.
- [x] `killed_at_any_step_keeps_old_or_new`: stop after each file step. The next start loads a whole jam, never a mix.
- [x] `disk_full_keeps_old_jam` and fails with a plain message.
- [x] `newer_schema_is_refused_not_damaged`: `schemaVersion = 2` fails, and the file is unchanged.
- [x] `missing_or_short_wav_loads_the_rest` and names what is missing.
- [x] `ids_cannot_leave_the_folder`: `../x` is refused.
- [x] `last_jam_is_hidden_from_the_list`.
- [x] `four_64_second_tracks_save_under_32_MB_of_heap`.

---

## Stage 4: Shape the sound

### A9. WAV export

**Files:** `data/storage/RealWavExporter.kt`; test.
**Decisions:** `MediaStore`, `Music/Tomo/`, `IS_PENDING` until done, 16-bit 48 kHz stereo. The returned content address goes straight to Android's share sheet.

**Tests:**
- [x] `header_and_length`: 48,000 frames of stereo is 192,044 bytes, and reads back equal.
- [x] `same_title_twice_makes_two_files`; `slashes_and_emoji_in_title_are_safe`.
- [x] `failure_removes_the_pending_file`.
- [ ] **Real check (Emilio):** the file opens in another app.

### A10. Turning the FM-1's knobs from the phone

**Files:** profiles and `GestureMidi` for Melodee, SLOOP, ORBIT, JAN3000, Stock V15 and V16, FM1 Open; tests.

**Tests:**
- [x] `v16_filter_cutoff`: full is `B0 48 6B` (CC 72, value 107), middle position 64 gives 54.
- [x] `v15_uses_cc_0_to_23`; `v16_uses_70_to_93`; `on_off_flips_between_position_63_and_64`.
- [x] `every_cc_stays_under_its_limit` for all positions 0 to 127 on every firmware.
- [x] `repeats_are_not_sent`: the same value twice sends once.
- [x] `fast_drag_keeps_the_last_value`: 1,000 moves in 100 ms send at most 30 messages, the last one included.
- [x] `v16_volume_is_not_offered`: CC 7 is not in its knobs, because it changes the system volume there.

---

## Stage 5: Use the FM-1's own keys and knobs

### A11. What the FM-1 is doing: screen text and chord name

**Files:** `core/midi/ScreenReader.kt`, `ChordNamer.kt`, tests; joined into `Fm1LinkCore`, filling every field of `Fm1Readout`.

**Tests:**
- [x] `hello_every_2_seconds_only_when_ready_and_supported`; never sent on Melodee.
- [x] `bye_on_stop`; `where_once_on_connect`.
- [x] `now_flag_replaces_text`; `keep_flag_stays_until_the_next_keep_or_5_seconds`.
- [x] `long_and_broken_text_is_safe`: 240 bytes, 0 bytes, no `F7`.
- [x] `chord_names_from_held_notes`: C, E, G is `C`; A, C, E, G is `Am7`; two notes give none. Works on every firmware.
- [x] `readout_updates_at_most_30_times_a_second` and ends on the newest.

### A12. The FM-1 leads the clock

**Files:** `core/midi/ClockFollower.kt`, test; fills `externalClock`.

**Tests** (120 BPM, 24 ticks a beat):
- [x] `ticks_alone_never_run`: 10 s of `F8` gives `bpm` 120 within 0.1 and `running = false`. This is Melodee standing still.
- [x] `start_then_first_tick_is_bar_one`: `barOneNanos` is the time of the first `F8` after `FA`.
- [x] `song_position_and_continue`: `F2` at 20 sixteenths, then `FB`. `barOneNanos` is 2.5 s before the next tick.
- [x] `stop_keeps_position_for_continue`.
- [x] `jitter_is_smoothed`: ticks shaken by up to 3 ms move `bpm` by less than 0.2.
- [x] `real_tempo_change_is_followed_within_2_beats`: 120 to 140.
- [x] `ticks_stop_for_1_second`: `running = false`. A missing tick alone does not stop it.

### A13. The other firmwares

**Files:** LOOM-8 and Stock V16 `GestureMidi`; the rest of the profile text; tests. `INFO` is its own pull request.

**Tests:**
- [x] `loom_throws_and_scenes`: `Throw(72,true)` is `9A 48 64`; scene 7 is `CA 07`; page knobs use CC 113 to 116.
- [x] `v16_key_lights`: `KeyLight(26,true)` is `90 1A 64`, off is velocity 0, and none is left on after unplug or stop.
- [x] `loom_audio_tip` says to pick Stereo; `sloop_old_version_note` shows when the version is unknown.
- [ ] **`INFO`, only on Emilio's yes:** quote from SLOOP, ORBIT and Felucca source that `F0 7D 46 4C 01 F7` only reads. Admit exactly those bytes, only after `FM-1_900`. `gate_drops_editor_commands` keeps passing for the other 127. Without his yes, or without that proof, asking once stays.

### A14. FM-1 keys for the sampler

**Files:** `core/midi/KeyEvents.kt`, test.

**Tests:**
- [x] `only_the_chosen_channel`: Channel 1 by default. Chord, bass and drum channels never reach the listener.
- [x] `fomni_strum_events`: a real strum from the FM-1 arrives; Tomo's own ribbon echo does not.
- [x] `key_to_listener_under_2_ms` on the JVM with the parser running at full speed.
- [x] `unplug_or_disarm_releases`.

---

## Stage 6: Finish

### A15. Long run and firmware table

**Files:** `docs/hardware/firmware-table.md`, fixes in owned folders.

- [x] `one_hour_soak`: scripted FM-1 with plug and unplug every 30 s, clock and notes at full speed. No stuck note, no growing memory.
- [x] Table of each firmware: tried on a real FM-1, or only checked against source. Never mark the second as the first.
- [x] Re-run A2's random-bytes test at 10,000,000 before the 1.0 build. *(Done on 2026-12-29 with `TOMO_GATE_ROUNDS=10000000`; run it again on the code that becomes 1.0.)*
