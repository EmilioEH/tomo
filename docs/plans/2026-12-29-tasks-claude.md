# Claude Duet's tasks (C1 to C25)

The sound and all the screens. Read the [shared plan](2026-12-29-tomo-build-plan.md) first: Section 3 has the types, Section 4 the rules and how each task runs. "Spec" below means the [design spec](../specs/2026-12-29-tomo-design.md).

Paths are short: `core/audio/` means `core/audio/src/main/kotlin/com/emilioeh/tomo/audio/`, tests go in the matching `src/test` folder, and `data/audio/` and `app/` follow the same pattern.

**Screens and the look.** Every screen task builds the layout and behavior from the spec in plain Material 3. Colors, type, shapes and motion come only from `app/ui/theme/`. The pictures are being drawn separately. Once Emilio approves them they go into `docs/design/`, and C24 applies them. Do not copy visual details from the old mockups.

**Every screen task also has these checks:** Roborazzi pictures at the Unfolded and Cover Screen sizes, at normal and 1.5x text; touch targets of 48 dp or more; a spoken label on every control; and nothing lost when folding (state is the same before and after the size change).

---

## Stage 1: Check the cable

### C1. Contracts and stand-ins

**Needs A1. Antigravity reviews this one before it merges.**

**Files:** `core/contracts/`: `Time.kt`, `Play.kt`, `Firmware.kt`, `Fm1Link.kt`, `Storage.kt`, exactly as in the shared plan. `core/fakes/`: `FakeFm1Link.kt`, `FakeMidiCheck.kt`, `InMemorySessionStore.kt`, `InMemorySettingsStore.kt`, `TonePcmSource.kt`, `RecordingKeyListener.kt`.

**Produces:**
```kotlin
class FakeFm1Link : Fm1Link {
    val performed: List<PlayGesture>
    fun plugIn(profile: FirmwareProfile); fun plugInUnknown(choices: List<FirmwareId>); fun unplug()
    fun pressKey(channel: Int, note: Int, velocity: Int, nanos: Long); fun sendClock(clock: BeatClock?)
}
class TonePcmSource(hz: Double, override val channels: Int, override val frames: Int) : PcmSource
```

**Tests:**
- [x] `fake_link_goes_through_connecting_to_ready`; `unplug_releases_everything_once`.
- [x] `in_memory_store_round_trip`; `session_doc_json_round_trip`.
- [x] `tone_source_reads_the_same_in_any_block_size`.

### C2. Sound in and out on Android

**Files:** `data/audio/`: `AndroidAudioHost.kt`, `CaptureManager.kt`, `RouteWatcher.kt`, `RoutePolicy.kt`, `TomoForegroundService.kt`, its manifest; tests.

**Produces:**
```kotlin
enum class CaptureOwner { IDLE, USB_FM1, FOLD_MIC, APP_PLAYBACK }
// fun interfaces with plain numbers, because Kotlin lambdas would box them on the audio thread
fun interface RenderCall { fun render(output: FloatArray, frames: Int, heardAtNanos: Long) }
fun interface CaptureSink { fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long) }
interface AudioHost {
    val status: StateFlow<HostStatus>   // route, sample rates, output and input delay in ms, dropouts, muted reason
    fun start(render: RenderCall); fun stop()
    fun setCapture(owner: CaptureOwner, sink: CaptureSink)
    fun permissionChanged()             // after he answers Android's microphone question
}
data class RouteDecision(val mute: Boolean, val plainReason: String?)
fun decideRoute(wanted: OutputRoute, actual: OutputRoute): RouteDecision
```

**Decisions:** low-latency `AudioTrack` with float output at 48 kHz. Record at the FM-1's own rate, so our resampler sees the drift. Start the foreground service while Tomo is visible, as media playback; add the microphone type only after permission. Android 17 silences background audio without an error, so check for a running service rather than for an exception.

**Tests:**
- [x] `speaker_wanted_but_fm1_got_it_mutes`, with a plain reason; it unmutes when the route is right again.
- [x] `only_one_capture_owner`: mic pauses USB, and USB comes back after.
- [x] `no_microphone_permission`: output still runs and status says what is missing. Asking again works.
- [x] `losing_the_sound_to_a_call_stops_and_waits_for_a_tap`.
- [x] `usb_audio_arriving_after_midi_and_before_it_both_work`.
- [x] `more_than_two_channels_warns`: 4 (Melodee) and 10 (LOOM-8).
- [x] `render_callback_error_goes_silent_and_reports`.

### C3. Measuring delay, drift and dropouts

**Files:** `core/audio/check/`: `ClickFinder.kt`, `DriftMeter.kt`, `DropoutMeter.kt`; `data/audio/PhoneCheck.kt`; tests.

**What it measures:**
- **Speaker to mic:** 20 clicks out of the phone, heard by its own mic.
- **Test note to FM-1 audio:** 20 notes through `MidiCheck.playTestNote`, found again in the USB audio.
- **Android's own estimate** for both directions, to compare with the two above.
- **10-minute run:** dropouts, drift in ppm, `getMemoryClass()`, and window sizes in dp for both screens.

**Tests** (made-up audio):
- [x] `finds_20_clicks_in_noise` at 20 dB above noise, each within 1 ms. With no clicks it reports none, not a guess.
- [x] `drift_of_plus_and_minus_1500_ppm_is_measured_within_20_ppm`.
- [x] `a_missing_block_counts_as_one_dropout`.

### C4. "Check my setup" screen, joined up

**Files:** `app/`: `MainActivity.kt`, `TomoGraph.kt` (builds every part by hand, no injection library), `check/CheckScreen.kt`, `check/ReportText.kt`; tests.
**Consumes:** A3's `createMidiCheck`, C2, C3.

**Tests:**
- [x] Two buttons, **Check phone sound** and **Check FM-1**. The second explains itself when nothing is plugged in.
- [x] `report_has_numbers_and_firmware_only`: no account, no phone ID, no file names.
- [x] **Share results** opens Android's share sheet with plain text.
- [x] `stopping_halfway_reports_what_it_has`.
- [x] **Real check (Emilio):** done, and he said yes to Stage 1 on 2026-12-29. Results, what was not measured, and what changes in later tasks: `docs/hardware/fold8-results.md`.

---

## Stage 2: Play

### C5. The engine, with its own sound

**Files:** `core/audio/`: `TomoAudioEngine.kt`, `EngineCommand.kt`, `CommandQueue.kt`, `KotlinDspEngine.kt`, `Transport.kt`, `PreviewSynth.kt`, `DrumVoices.kt`, `Metronome.kt`, `Limiter.kt`; tests.

**Produces:**
```kotlin
interface TomoAudioEngine : PlayTarget {             // PlayTarget = the preview synth and drums
    val fm1Input: PcmInput
    val captureInput: PcmInput                       // mic or app audio, for the sampler
    val snapshot: EngineSnapshot                     // latest copy: clock, beat, tracks, levels. Any thread
    fun post(command: EngineCommand): Boolean        // any thread, lock-free; false when full
    fun renderBlock(output: FloatArray, frames: Int, heardAtNanos: Long) // audio thread only
}
interface PcmInput {
    fun open(sampleRate: Int, channels: Int)
    fun write(samples: ShortArray, frames: Int): Int // capture thread only; returns frames taken
    fun close()
}
sealed interface EngineCommand                       // later tasks add their own
data class SetTempo(val bpm: Double) : EngineCommand // 60..200
data class SetRunning(val running: Boolean) : EngineCommand
data class SetMetronome(val on: Boolean) : EngineCommand
data class SetPreviewAudible(val audible: Boolean) : EngineCommand // false fades held notes over 50 ms
```

**Tests:**
- [x] `render_allocates_nothing`: thread allocation counter stays at 0 over 10,000 blocks with every feature on. Later tasks extend this same test.
- [x] `same_commands_same_sound`: two runs match, and blocks of 128 and 256 match.
- [x] `metronome_is_on_the_beat`: at 120 BPM, clicks at frames 0, 24,000, 48,000.
- [x] `clock_is_when_it_is_heard`: `barOneNanos` includes the output delay, and is republished every 500 ms or sooner.
- [x] `strings_follow_the_chord`: after C major, zones 0 to 3 play C, E, G, C.
- [x] `limiter_never_passes_minus_1_dBFS` (0.8913) on full-scale noise. Its look-ahead delay is reported for C11.
- [x] `no_bad_numbers`: 1,000,000 random commands give no NaN or infinity.
- [x] `twenty_notes_at_once_steal_the_oldest` without a click.

### C6. App shell

**Files:** `app/`: `TomoModel.kt` (lives in `TomoGraph`, so no Android view model is needed), `PlayRouter.kt`, `ui/TomoShell.kt`, `ui/StatusBar.kt`, `ui/theme/`; tests.

**Decisions:** Unfolded is 600 dp or more on both sides, otherwise Cover Screen (on its side, the Cover Screen is 751 x 475). Count sound gaps during play and show them, with the minutes played, on "Check my setup" and in **Share results**. Pages: `Play`, `Tape`, `FX & Sample`, `FM-1`. A page not built yet is hidden, not empty. Engine, link and service outlive the activity.

**Tests:**
- [x] `router_sends_to_fm1_only_when_ready`; in every other state the preview synth plays.
- [x] `switching_target_lets_go_on_both_sides`, holding a chord while plugging in.
- [x] `ask_which_firmware_shows_a_choice_once`, and the pill can change it later.
- [x] `badge_reads` "UC25HQ80 (set by you)" from the setting, and never warns.
- [x] `half_opened_keeps_unfolded`; `folding_does_not_restart_sound_or_midi`.
- [x] `status_bar_sets_tempo`: typing, tap tempo (4 taps 500 ms apart give 120), metronome switch and 4 beat dots.
- [x] `nothing_hides_under_system_bars`.

### C7. `Play` page

**Files:** `app/play/`: `PlayScreen.kt`, `ChordPads.kt`, `StringRibbon.kt`, `ScalePads.kt`, `DrumPads.kt`, `ScenePads.kt`, `PlayState.kt`; tests.
**Decisions:** the profile's `playSurface` picks the layout; with no FM-1, chords and strings. Default key C major. The sample strip appears in C17.

**Tests:**
- [x] `chord_buttons`: `F, C, G, Dm, Am, Em, G7, Bb`. `Minor` turns F into F minor; `+7th` turns Am into A minor 7th. `Hold` keeps the last chord.
- [x] `ribbon_slide_plays_each_zone_once`, 0 to 15 in order, even in one fast swipe.
- [x] `ten_fingers_down_and_up_leaves_nothing_sounding`, and so does a touch the system cancels.
- [x] `scale_pads_never_leave_the_key`, for all 12 keys.
- [x] `loom_pads_send_72_to_95_and_scenes_0_to_7`; `fomni_rhythm_button_shows_only_on_fomni` and, for the phone's own beat, with no FM-1.
- [x] `key_lights_follow_the_scale_on_v16`, off by default and hidden on every other firmware.

### C8. Kid Lock, joined up for Stage 2

**Files:** `app/kidlock/KidLock.kt`, `KidLockScreen.kt`; `TomoGraph.kt` switches to A5's `createFm1Link` and A6's `createStorage`; tests.

**Tests:**
- [x] `one_tap_in_two_second_hold_out`: 1.9 s stays locked, 2.0 s leaves, and moving off the button starts over.
- [x] `mashing_never_unlocks`: 10,000 random touches of up to 10 fingers.
- [x] `locked_hides_navigation_clear_delete_effects_and_settings`.
- [x] Offers Android screen pinning, and says in one line that Home still works without it.
- [ ] **Real check (Emilio):** the Stage 2 list.

---

## Stage 3: Loop

### C9. Taking in the FM-1's sound without clicks

**Files:** `core/audio/AdaptiveResampler.kt`, `RingInput.kt`; tests.

**From Stage 1:** the FM-1's sound comes in lumps, so follow its times or an averaged buffer level. `GapMeter` watches it for real gaps.

**Tests:**
- [x] `thirty_minutes_at_plus_and_minus_1500_ppm`: from 44.1 kHz, no empty and no full buffer, run faster than real time.
- [x] `pitch_stays_steady`: a 1 kHz tone moves less than 3 cents while it adapts.
- [x] `late_blocks_of_up_to_40_ms_are_hidden`; a longer gap fades instead of clicking.
- [x] `48_kHz_input_works`; `four_and_ten_channels_use_the_first_two`.

### C10. Four-track looper

**Files:** `core/audio/tape/`: `Looper.kt`, `Track.kt`, `TapeMemory.kt`; tests.

**Produces:** commands `TapTrack(track)`, `SetOverdub(track, on)`, `Undo(track)`, `ClearTrack(track)`, `SetTrack(track, volume, muted)`, `SetLoopBars(2|4|8|16)`, `SetTrackLength(track, multiplier)`, `SetRecordSource(FM1_AND_SAMPLER|FM1_ONLY|SAMPLER_ONLY)`; and `fun freezeTracks(): FrozenTracks`, which gives a `PcmSource` per track for A8.

**Decisions:** tracks are dry. "Sampler" as a source includes the preview synth and drums. Reserve a track's memory when it is armed, off the audio thread. While tracks are frozen for saving, starting an overdub waits and the pad says "Saving". One recording at a time.

**Tests** (4 bars at 120 BPM is 384,000 frames):
- [x] `empty_wait_rec_play`: tap mid-bar, recording starts at the next Bar 1 and loops after 384,000 frames.
- [x] `second_tap_ends_early_on_the_bar`; `tap_while_playing_mutes`.
- [x] `early_first_note_is_kept`: a note 100 ms before Bar 1 is heard at the end of the loop, not lost.
- [x] `loop_seam_has_no_click`.
- [x] `overdub_then_undo_is_exact`; undo swaps buffers and copies nothing on the audio thread.
- [x] `input_lost_mid_recording_fills_silence_and_stays_in_time`; `stop_mid_recording_keeps_it`.
- [x] `memory_at_the_worst_case`: 4 tracks with undo at 16 bars and 60 BPM use 100 MB of direct buffers or less. When memory is refused, the pad says so and nothing crashes.
- [x] `freeze_does_not_change_while_playing_and_overdubbing`.

### C11. Recordings land on the beat

**Files:** `core/audio/DelayFix.kt`, `core/audio/check/TapAlong.kt`; `app/check/CalibrateSheet.kt`; tests.

**Decisions:** shift each source before mixing onto the track. FM-1 audio moves back by output delay + input delay + trim. Sounds made inside Tomo move back by output delay + trim. Output delay includes the limiter's look-ahead. Input delay includes our own buffer. Trim is `-80..80 ms` for each `OutputRoute`. Calibration: play 8 notes along with the metronome, and Tomo sets the trim to the middle result. It is optional, for when loops feel late.

**From Stage 1:** the `SPEAKER` trim starts at +22 ms. Melodee's USB sound is 11.6 ms older than Android says.

**Tests:**
- [x] `fm1_note_played_on_the_heard_beat_lands_within_1_ms`, for output 5 to 200 ms and input 5 to 60 ms.
- [x] `inside_sounds_shift_by_output_only`; `both_sources_on_one_track_line_up`.
- [x] `delay_changing_mid_recording_does_not_tear`: use the value from when recording started.
- [x] `tap_along_ignores_two_wild_taps`; fewer than 5 usable taps changes nothing and says so.
- [x] `trim_is_kept_per_route`.

### C12. Tempo, loop length and Tape Stop

**Files:** `core/audio/tape/Varispeed.kt`, `TapeStop.kt`; tests.

**Tests:**
- [x] `120_to_130_raises_pitch_1.39_semitones`, and the loop stays in time.
- [x] `grow_4_to_8_repeats_and_shrink_8_to_4_loses_nothing`: growing back returns the whole take.
- [x] `half_and_double_length_tracks_stay_in_time` through 8 passes of the main loop.
- [x] `tape_stop_takes_450_ms_and_the_clock_runs_on`.
- [x] `release_rejoins_the_beat`: within 1 ms of the master position, with no click, after holds of 0.1, 1 and 10 s.
- [x] `metronome_is_quiet_during_the_brake`; the live FM-1 and samples are not braked.
- [x] `clear_or_resize_during_tape_stop_is_safe`.

### C13. `Tape` page, joined up for Stage 3

**Files:** `app/tape/`: `TapeScreen.kt`, `LoopPad.kt`, `TapeHeader.kt`, `sessions/SessionSheet.kt`, `sessions/LastJam.kt`; tests. Joins A7 (`driveClock`) and A8.

**Tests:**
- [x] `pad_words_follow_state`: Empty, Wait, Recording, Playing, Muted, Saving.
- [x] `tempo_change_with_loops_warns_first`, once per jam.
- [x] `clear_and_delete_need_a_second_step`; both are hidden in Kid Lock.
- [x] `clock_tip_shows_only_on_melodee`.
- [x] `last_jam`: after each finished recording Tomo saves it in the background. If the app is closed, the next start offers it. Saving a named jam clears the offer.
- [x] `save_failure_says_the_old_jam_is_safe`.
- [x] Mini tape strip beside `Play` when unfolded.
- [ ] **Real check (Emilio):** the Stage 3 list.

---

## Stage 4: Shape the sound

### C14. Effects

**Files:** `core/audio/fx/`: `Rack.kt`, `Filter.kt`, `TapeCharacter.kt`, `Compressor.kt`, `TempoDelay.kt`, `Reverb.kt`, `Presets.kt`; tests.
**Order, fixed by the spec:** filter, compressor, delay, reverb, tape character (second until 2026-12-31), limiter. The metronome skips the rack.
**Presets:** `Clean`, `Warm Cassette`, `Dreamy Harp`, `Dub Echo`, `Lo-Fi Toy`.

**Tests:**
- [x] `clean_preset_changes_nothing` apart from the limiter.
- [x] `delay_times_at_120`: `1/8` 12,000 frames, `1/8D` 18,000, `1/4` 24,000, `1/4D` 36,000, `1/2` 48,000. A tempo change glides.
- [x] `warmth_is_one_processor`: the `Tape` slider and the `FX` knob move the same value.
- [x] `presets_are_within_3_dB_of_each_other` on the same loop.
- [x] `every_knob_at_both_ends_is_stable` for 60 s, and turning a knob does not click.
- [x] `tails_ring_out_after_stop`.

### C15. Sample player

**Files:** `core/audio/sampler/`: `SampleSlot.kt`, `SamplePlayer.kt`, `SampleEdits.kt`; tests.
**Produces:** commands `SampleOn(slot, note, velocity)`, `SampleOff(slot, note)`, `SetSample(slot, ...)`, `StartCapture(slot)`, `StopCapture`. Note 60 plays at the recorded pitch.

**Tests:**
- [x] `note_72_is_twice_as_fast`; `seventh_voice_steals_the_oldest`.
- [x] `one_shot_loop_and_gate`; `reverse_and_normalize_do_not_change_the_original`.
- [x] `capture_stops_at_30_seconds`; `start_after_end_is_refused`; `trim_edges_do_not_click`.
- [x] `replacing_a_slot_while_it_plays_is_safe`.

### C16. Sampling from the mic and from files

**Files:** `data/audio/MicSampler.kt`, `FileSampleDecoder.kt`; tests.

**Tests:**
- [x] `mic_is_mono_and_pauses_fm1_capture`, and the monitor is muted unless headphones are chosen.
- [x] `file_formats`: WAV, MP3, M4A and OGG at 44.1 and 48 kHz decode to 48 kHz.
- [x] `long_file_offers_the_first_30_seconds`; `broken_or_silent_file_says_so`.
- [x] `picking_nothing_changes_nothing`.

### C17. `FX & Sample` page

**Files:** `app/fxsample/`: `FxSampleScreen.kt`, `Waveform.kt`, `SampleKeys.kt`, `XyPad.kt`; sample strip in `app/play/`; tests.

**Tests:**
- [x] `words`: no attack, resonance, threshold or LFO on the page.
- [x] `record_trim_play_in_three_taps` from an empty slot.
- [x] `xy_pad_moves_phone_effects_or_live_fm1_knobs`; the FM-1 choice is hidden when no knob is `live`.
- [x] `xy_presets_are_kept_per_firmware`.

### C18. Mixdown, joined up for Stage 4

**Files:** `core/audio/Mixdown.kt` (`fun mixdown(tracks: FrozenTracks, fx: Map<String, Float>, bpm: Double, repeats: Int): PcmSource`, faster than real time, with effects; 2 repeats unless he picks 1, 4 or 8); `app/tape/sessions/ExportSheet.kt`; tests. Joins A9, A10.

**Tests:**
- [x] `mixdown_matches_what_plays` within 0.1 dB, and playing on is not disturbed.
- [x] `tail_is_included`; `cancel_leaves_no_file`.
- [x] `samples_and_effects_come_back_with_a_saved_jam`.
- [ ] **Real check (Emilio):** the Stage 4 list.

---

## Stage 5: Use the FM-1's own keys and knobs

### C19. `FM-1` page

**Files:** `app/fm1/`: `Fm1Screen.kt`, `Faceplate.kt`, `KeyMap.kt`, `Knob.kt`; tests.

**Tests:**
- [x] `every_firmware_draws_without_cut_text`, both layouts. Cover Screen shows 4 pads and cards, not 27 tiny keys.
- [x] `printed_name_faint_real_job_bold`.
- [x] `fomni_knobs_say_live_sync_and_cannot_be_dragged`; its `MASTER` warns that it also turns down USB sound.
- [x] `readout_follows_the_link`; `no_fm1_explains_how_to_plug_in`.

### C20. Samples from the FM-1's keys

**Files:** `core/audio/KeyRouter.kt`; status bar toggle; tests. Joins A14.

**Tests:**
- [x] `piano_keys_play_notes`; `fomni_says_strum_your_sample`.
- [x] `arming_sets_sampler_only_and_disarming_restores` the record source he had.
- [x] `stays_armed_when_changing_page`; `unplug_lets_go`.
- [x] `burst_of_200_notes_drops_none_and_never_blocks_midi`.

### C21. Following the FM-1's clock

**Files:** `core/audio/ClockChaser.kt`; `INT` and `FOLLOW` switch and `Sync Bar 1`; tests. Joins A12.

**Tests:**
- [x] `ticks_without_start_do_not_start_the_tape`.
- [x] `stays_within_5_ms_for_30_minutes` against a clock 1,500 ppm off, bending speed by at most 0.5% to catch up.
- [x] `sync_bar_1_starts_or_moves_the_bar`.
- [x] `song_position_wraps_to_the_loop`: `barOneNanos` 5 bars back in a 4-bar loop plays bar 2.
- [x] `fm1_stop_stops_the_tape_and_keeps_the_place`; `clock_lost_mid_recording_keeps_the_recording`.

### C22. Where the sound goes

**Files:** `data/audio/` routes; `app/ui/OutputSheet.kt`; tests.

**Tests:**
- [x] `live_monitor_is_off_at_every_start`, and carries FM-1 sound through the effects when he turns it on.
- [x] `fm1_return_forces_live_monitor_off`, and so does Bluetooth. Turning either off does not turn the monitor back on.
- [x] `return_sends_tomo_sound_only`: no FM-1 input in it.
- [x] `return_offered_only_when_the_profile_allows`; Melodee shows the `USB VOLUME` tip.
- [x] `route_disappears`: falls back to the speaker, monitor off, tape stopped rather than blasting out loud.
- [x] `bluetooth_warns_once_about_delay`.

### C23. Sampling another app, joined up for Stage 5

**Files:** `data/audio/PlaybackCaptureBridge.kt`; tests. Joins A11 and A13.
**Order, fixed by the spec:** consent, service type, register callback, `getMediaProjection()`. Capture media and game sound, exclude Tomo.

**Tests:**
- [x] `asks_every_time`; `saying_no_returns_to_the_page`.
- [x] `screen_lock_keeps_what_was_recorded_and_returns_to_usb`.
- [x] `three_seconds_of_silence_says` "This app doesn't allow recording".
- [x] `tomo_never_records_itself`.
- [ ] Try closing the Fold during capture, and note in `docs/hardware/` whether it locks.
- [ ] **Real check (Emilio):** the Stage 5 list.

---

## Stage 6: Finish

### C24. The approved look

**Needs Emilio's approved pictures in `docs/design/`. Can run at any time after C6, stage by stage.**

- [ ] Theme, icon and motion match the approved pictures at both sizes, side by side in the pull request.
- [x] Beat motion follows `EngineSnapshot`, never its own timer. Android's "remove animations" setting stops it.
- [x] Text contrast is 4.5:1 or better. State is never shown by color alone.
- [ ] No dropouts added: repeat the 10-minute run with animations on.

### C25. Is Kotlin fast enough?

**Runs after C5 instead if Stage 1 or 2 shows more than 1 dropout in 10 minutes.**

- [ ] On the Fold: 10 minutes with 4 loops, 6 sample voices, all effects and the FM-1 plugged in, folding every minute.
- [ ] 1 dropout or fewer: keep Kotlin, write the number in `docs/hardware/`.
- [ ] More: write a C++/Oboe host and engine behind the same `TomoAudioEngine`. Every `core/audio` test must pass against it before it replaces the Kotlin one.
- [ ] Version 1.0 is released only on Emilio's yes, after the Stage 6 list.
