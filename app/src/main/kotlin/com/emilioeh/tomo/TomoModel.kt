package com.emilioeh.tomo

import com.emilioeh.tomo.audio.Follow
import com.emilioeh.tomo.audio.SetDelays
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.SyncBarOne
import com.emilioeh.tomo.audio.check.tapAlong
import com.emilioeh.tomo.audio.fx.FxKnob
import com.emilioeh.tomo.audio.fx.FxPreset
import com.emilioeh.tomo.audio.fx.SetFx
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.audio.sampler.SLOTS
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.SampleOff
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.SetSample
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.tape.ClearTrack
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.SetLoopBars
import com.emilioeh.tomo.audio.tape.SetOverdub
import com.emilioeh.tomo.audio.tape.SetRecordSource
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.audio.tape.SetTapeStop
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetTrackLength
import com.emilioeh.tomo.audio.tape.TRACKS
import com.emilioeh.tomo.audio.tape.TapTrack
import com.emilioeh.tomo.audio.tape.TapeSnapshot
import com.emilioeh.tomo.audio.tape.Undo
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.contracts.PlayTarget
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.contracts.TrackDoc
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.contracts.XyPreset
import com.emilioeh.tomo.data.audio.FileDecodeResult
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.data.audio.OutputPolicyState
import com.emilioeh.tomo.data.audio.initialOutputPolicy
import com.emilioeh.tomo.fxsample.SampleSlotState
import com.emilioeh.tomo.play.PlayModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Top-level pages kept free of Compose types so [TomoModel] stays pure Kotlin. */
enum class AppPage { PLAY, TAPE, SOUND, FM1 }

/** Who drives the musical clock. */
enum class ClockMode { INT, FOLLOW }

enum class SamplingSource { MIC, APP }

data class SamplingState(
    val active: Boolean = false,
    val source: SamplingSource = SamplingSource.MIC,
    val slot: Int = 0,
    val seconds: Float = 0f,
    val notice: String? = null,
)

data class ExportState(
    val running: Boolean = false,
    val repeats: Int = 2,
    val exported: ExportedWav? = null,
    val error: String? = null,
)

/** What can slide in over a page. */
enum class Sheet { TEMPO, DEVICE, FIRMWARE, KEY, SOUND, SESSIONS, CALIBRATE, EXPORT }

data class TomoUi(
    val link: LinkState = LinkState.Unplugged,
    val bpm: Int = 96,
    val metronome: Boolean = false,
    /** What the phone sounds like when it plays by itself. */
    val sound: SoundCharacter = SoundCharacter.SOFT_PIANO,
    val kidLock: Boolean = false,
    val sheet: Sheet? = null,
    val route: OutputRoute? = null,
    val page: AppPage = AppPage.PLAY,
    val clockMode: ClockMode = ClockMode.INT,
    val tape: TapeSnapshot = emptyTapeSnapshot(),
    val selectedTrack: Int = 0,
    val fx: Map<FxKnob, Float> = defaultFx(),
    val activePreset: FxPreset? = FxPreset.CLEAN,
    val sampleSlots: List<SampleSlotState> = List(SLOTS) { SampleSlotState(it) },
    val selectedSampleSlot: Int = 0,
    val soundsPlaying: Int = 0,
    val soundTab: Int = 0,
    val sampleNotice: String? = null,
    val sampling: SamplingState = SamplingState(),
    val export: ExportState = ExportState(),
    val xyPresets: Map<String, List<XyPreset>> = emptyMap(),
    val xyModeFm1: Boolean = false,
    val xyX: Float = 0.5f,
    val xyY: Float = 0.25f,
    val tempoWarnPendingBpm: Int? = null,
    val tempoWarnedThisJam: Boolean = false,
    val savedSessions: List<SessionSummary> = emptyList(),
    val lastJamAvailable: Boolean = false,
    val saveNotice: String? = null,
    val calibrationNotes: List<Long> = emptyList(),
    val calibrationMessage: String? = null,
    val calibrationResultMs: Int? = null,
    val delayTrims: Map<OutputRoute, Int> = emptyMap(),
    val outputPolicy: OutputPolicyState = initialOutputPolicy(),
    val externalClockSeen: Boolean = false,
    private val phoneProblem: String? = null,
    private val phoneNeedsATap: Boolean = false,
    private val chipInSettings: String = TomoSettings().flashChip,
) {
    val fm1Ready: Boolean get() = link is LinkState.Ready

    val activeRoute: OutputRoute get() = route ?: OutputRoute.SPEAKER

    fun trimMsFor(target: OutputRoute): Int = delayTrims[target] ?: defaultTrimMs(target)

    /** With an FM-1 the phone only clicks or plays tape, so he can play along with music from another app. */
    private val phoneMatters get() = !fm1Ready || metronome || tape.playing

    /** Why he hears nothing, in plain words. */
    val soundProblem: String? get() = phoneProblem.takeIf { phoneMatters }
    val soundNeedsATap: Boolean get() = phoneNeedsATap && phoneMatters

    /** With no FM-1, the phone has chords and strings. */
    val surface: PlaySurface get() = (link as? LinkState.Ready)?.profile?.playSurface ?: PlaySurface.CHORDS_AND_RIBBON

    /** Only ever says where the name comes from. No firmware reports the chip reliably, so it never warns. */
    val badge: String
        get() = when (link) {
            is LinkState.Ready -> if (link.chipSource == ChipSource.REPORTED) "${link.chip} (said by the FM-1)" else "${link.chip} (set by you)"
            else -> "$chipInSettings (set by you)"
        }
}

private fun defaultFx(): Map<FxKnob, Float> = FxKnob.entries.associateWith { it.start }

private fun defaultTrimMs(route: OutputRoute): Int = if (route == OutputRoute.SPEAKER) TomoModel.DEFAULT_SPEAKER_TRIM_MS else 0

private fun emptyTapeSnapshot(): TapeSnapshot = TapeSnapshot(
    playing = false,
    loopBars = 4,
    zeroBeat = 0.0,
    braking = false,
    source = RecordSource.FM1_AND_SAMPLER,
    loops = List(TRACKS) {
        com.emilioeh.tomo.audio.tape.LoopSnapshot(
            state = LoopState.EMPTY,
            bars = 0,
            times = 1f,
            volume = 0.8f,
            muted = false,
            overdub = false,
            canUndo = false,
            hasPhone = false,
            hasFm1 = false,
            peaks = null,
            fromBeat = 0.0,
            untilBeat = 0.0,
        )
    },
    changes = 0,
)

private object EmptySessionStore : SessionStore {
    override val sessions: Flow<List<SessionSummary>> = emptyFlow()
    override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> =
        Result.failure(UnsupportedOperationException("Session storage unavailable."))
    override suspend fun load(id: String): Result<LoadedSession> =
        Result.failure(NoSuchElementException("No saved jam."))
    override suspend fun delete(id: String): Result<Unit> = Result.success(Unit)
}

private object EmptyWavExporter : WavExporter {
    override suspend fun export(title: String, mix: PcmSource) =
        Result.failure<com.emilioeh.tomo.contracts.ExportedWav>(UnsupportedOperationException("WAV export unavailable."))
}

data class CaptureHooks(
    val onStartMic: ((OutputRoute?, (Sound?) -> Unit) -> Boolean)? = null,
    val onStopMic: (() -> Sound?)? = null,
    val onStopApp: (() -> Sound?)? = null,
)

/** Everything the screens show and do. It lives as long as the app, so folding never disturbs it. Main thread only. */
class TomoModel(
    private val link: Fm1Link,
    val phone: PhoneSound,
    private val settings: SettingsStore,
    audio: StateFlow<HostStatus>,
    private val restartSound: () -> Unit,
    private val scope: CoroutineScope,
    private val sessions: SessionStore = EmptySessionStore,
    private val exporter: WavExporter = EmptyWavExporter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val captureHooks: CaptureHooks = CaptureHooks(),
) {
    private val _ui = MutableStateFlow(TomoUi(tape = phone.snapshot.tape))
    val ui: StateFlow<TomoUi> = _ui

    private val router = PlayRouter(link, phone) { onSwitch(it) }

    /** Touching a pad is also the tap that brings back sound a call took away. */
    val play = PlayModel(object : PlayTarget {
        override fun perform(gesture: PlayGesture): Boolean {
            if (_ui.value.soundNeedsATap && gesture.starts) restartSound()
            return router.perform(gesture)
        }
    })

    private val taps = TapTempo()
    private var soundKnown = false
    private var taste: Job? = null
    private var pollJob: Job? = null
    private var autoSaveJob: Job? = null
    private var exportJob: Job? = null
    private var audioRunning = false
    private var lastDrivenRunning = false
    private var lastDrivenBpm = -1.0
    private var lastAppliedRoute: OutputRoute? = null
    private var lastAppliedTrim = Int.MIN_VALUE
    private var lastSeenTapeChanges = phone.snapshot.tape.changes

    init {
        phone.setTempo(_ui.value.bpm)
        fun follow(work: suspend () -> Unit) = scope.launch(start = CoroutineStart.UNDISPATCHED) { work() }
        follow {
            settings.settings.collect { saved ->
                _ui.update { it.copy(chipInSettings = saved.flashChip, delayTrims = saved.delayTrimMs, xyPresets = saved.xyPresets) }
                if (!soundKnown) useSound(SoundCharacter.named(saved.previewSound))
                applyDelayTrim()
            }
        }
        follow {
            audio.collect { now ->
                audioRunning = now.running
                _ui.update { it.copy(route = now.route, phoneProblem = now.stoppedReason ?: now.mutedReason, phoneNeedsATap = now.stoppedReason != null) }
                applyDelayTrim()
                updatePolling()
            }
        }
        follow { link.state.collect(::onLink) }
        follow {
            link.externalClock.collect { ext ->
                _ui.update { it.copy(externalClockSeen = ext != null) }
                if (_ui.value.clockMode == ClockMode.FOLLOW) {
                    phone.post(Follow(ext))
                    syncFromSnapshot()
                }
            }
        }
        follow {
            sessions.sessions.collect { list ->
                _ui.update { it.copy(savedSessions = list) }
            }
        }
        follow {
            val found = withContext(ioDispatcher) { sessions.load(LAST_JAM_ID).isSuccess }
            if (found) _ui.update { it.copy(lastJamAvailable = true) }
        }
        follow { router.follow() }
        follow { play.state.map { it.rhythm }.distinctUntilChanged().collect { runBeatIfNeeded() } }
    }

    private fun onLink(state: LinkState) {
        _ui.update {
            it.copy(
                link = state,
                sheet = when {
                    state is LinkState.AskWhichFirmware && it.link !is LinkState.AskWhichFirmware && !it.kidLock -> Sheet.FIRMWARE
                    state !is LinkState.AskWhichFirmware && it.sheet == Sheet.FIRMWARE -> null
                    state is LinkState.Ready && it.sheet == Sheet.SOUND -> null // the FM-1 has its own sounds
                    else -> it.sheet
                },
            )
        }
        updatePolling()
    }

    private fun onSwitch(ready: LinkState.Ready?) {
        play.forget()
        play.stringsAreNotes = ready != null && ready.profile.playSurface != PlaySurface.CHORDS_AND_RIBBON
    }

    // ---- pages & sheets

    fun selectPage(page: AppPage) {
        if (!_ui.value.kidLock) _ui.update { it.copy(page = page) }
    }

    fun openDevice() = open(if (_ui.value.link is LinkState.AskWhichFirmware) Sheet.FIRMWARE else Sheet.DEVICE)

    fun chooseFirmware(id: FirmwareId) {
        play.letGo()
        link.chooseFirmware(id)
        closeSheet()
    }

    fun open(sheet: Sheet) {
        if (sheet == Sheet.CALIBRATE) startCalibrationSession()
        _ui.update { if (it.kidLock) it else it.copy(sheet = sheet) }
    }

    fun closeSheet() = _ui.update { it.copy(sheet = null) }

    fun dismissSaveNotice() = _ui.update { it.copy(saveNotice = null) }

    // ---- tempo & clock

    fun setBpm(bpm: Int) {
        val inside = bpm.coerceIn(SLOWEST_BPM, FASTEST_BPM)
        _ui.update { it.copy(bpm = inside, tempoWarnPendingBpm = null) }
        phone.setTempo(inside)
        syncClockLead()
    }

    /** Warns once per jam when loops exist, because changing tempo pitches them like tape. */
    fun requestBpmChange(bpm: Int) {
        val inside = bpm.coerceIn(SLOWEST_BPM, FASTEST_BPM)
        val now = _ui.value
        if (inside == now.bpm) return
        if (now.tape.hasLoops && !now.tempoWarnedThisJam) {
            _ui.update { it.copy(tempoWarnPendingBpm = inside) }
        } else {
            setBpm(inside)
        }
    }

    fun confirmBpmChange() {
        val pending = _ui.value.tempoWarnPendingBpm ?: return
        _ui.update { it.copy(tempoWarnedThisJam = true, tempoWarnPendingBpm = null) }
        setBpm(pending)
    }

    fun cancelBpmChange() = _ui.update { it.copy(tempoWarnPendingBpm = null) }

    fun tapTempo(nanos: Long) {
        taps.tap(nanos)?.let(::requestBpmChange)
    }

    fun setMetronome(on: Boolean) {
        _ui.update { it.copy(metronome = on) }
        phone.setMetronome(on)
        runBeatIfNeeded()
    }

    fun setClockMode(mode: ClockMode) {
        _ui.update { it.copy(clockMode = mode) }
        if (mode == ClockMode.FOLLOW) {
            lastDrivenRunning = false
            link.driveClock(null)
            phone.post(Follow(link.externalClock.value))
        } else {
            phone.post(Follow(null))
            syncClockLead(force = true)
        }
        syncFromSnapshot()
    }

    fun syncBarOne(nanos: Long = System.nanoTime()) {
        if (_ui.value.clockMode == ClockMode.FOLLOW) {
            phone.post(SyncBarOne(nanos))
            syncFromSnapshot()
        }
    }

    private fun runBeatIfNeeded() {
        phone.setRunning(beatIsOn)
        syncClockLead()
        updatePolling()
    }

    private fun syncClockLead(force: Boolean = false) {
        val ui = _ui.value
        if (ui.clockMode != ClockMode.INT) return
        val clock = phone.snapshot.clock
        val running = clock.running || beatIsOn || ui.tape.playing
        val effective = BeatClock(running = running, bpm = ui.bpm.toDouble(), barOneNanos = clock.barOneNanos)
        if (force || running != lastDrivenRunning || effective.bpm != lastDrivenBpm) {
            lastDrivenRunning = running
            lastDrivenBpm = effective.bpm
            link.driveClock(if (running) effective else null)
        }
    }

    /** The phone keeps a beat for the metronome and for its own drums. The FM-1 keeps its own. */
    val beatIsOn: Boolean get() = _ui.value.metronome || (play.state.value.rhythm && !router.toFm1)

    fun startSoundAgain() = restartSound()

    /** True while something is meant to go on although nobody touches Tomo. */
    val keepsPlaying: Boolean get() = _ui.value.metronome || play.state.value.rhythm || _ui.value.tape.playing

    fun allQuiet() {
        setMetronome(false)
        setTapePlaying(false)
        play.letGo()
        lastDrivenRunning = false
        link.driveClock(null)
    }

    // ---- delay trim & calibration (C11)

    private fun applyDelayTrim() {
        val route = _ui.value.activeRoute
        val trim = _ui.value.trimMsFor(route)
        if (route == lastAppliedRoute && trim == lastAppliedTrim) return
        lastAppliedRoute = route
        lastAppliedTrim = trim
        phone.post(SetDelays(trim, MELODEE_HIDDEN_USB_MS))
    }

    private fun startCalibrationSession() {
        _ui.update { it.copy(calibrationNotes = emptyList(), calibrationMessage = null, calibrationResultMs = null) }
    }

    fun recordCalibrationTap(nanos: Long = System.nanoTime()) {
        if (!_ui.value.metronome) setMetronome(true)
        val notes = (_ui.value.calibrationNotes + nanos).takeLast(CALIBRATION_TAPS)
        if (notes.size < CALIBRATION_TAPS) {
            _ui.update { it.copy(calibrationNotes = notes, calibrationMessage = "Tap ${notes.size} of $CALIBRATION_TAPS", calibrationResultMs = null) }
            return
        }
        val clock = phone.clock
        val result = tapAlong(notes, clock.barOneNanos, clock.bpm)
        val measured = result.trimMs
        if (measured == null) {
            _ui.update {
                it.copy(
                    calibrationNotes = emptyList(),
                    calibrationResultMs = null,
                    calibrationMessage = "Need at least 5 steady taps — nothing changed.",
                )
            }
        } else {
            _ui.update {
                it.copy(
                    calibrationNotes = notes,
                    calibrationResultMs = measured,
                    calibrationMessage = "Measured ${signedMs(measured)} from ${result.usable} steady taps.",
                )
            }
        }
    }

    fun saveCalibratedTrim(trimMs: Int, targetRoute: OutputRoute = _ui.value.activeRoute) {
        val clamped = trimMs.coerceIn(MIN_TRIM_MS, MAX_TRIM_MS)
        val nextMap = _ui.value.delayTrims + (targetRoute to clamped)
        _ui.update {
            it.copy(
                delayTrims = nextMap,
                calibrationMessage = "Saved ${signedMs(clamped)} for ${routeName(targetRoute)}.",
                calibrationResultMs = clamped,
            )
        }
        applyDelayTrim()
        scope.launch { settings.update { it.copy(delayTrimMs = it.delayTrimMs + (targetRoute to clamped)) } }
    }

    fun resetCalibratedTrim(targetRoute: OutputRoute = _ui.value.activeRoute) {
        val nextMap = _ui.value.delayTrims - targetRoute
        _ui.update {
            it.copy(
                delayTrims = nextMap,
                calibrationResultMs = null,
                calibrationNotes = emptyList(),
                calibrationMessage = "Reset ${routeName(targetRoute)} to ${signedMs(defaultTrimMs(targetRoute))}.",
            )
        }
        applyDelayTrim()
        scope.launch { settings.update { it.copy(delayTrimMs = it.delayTrimMs - targetRoute) } }
    }

    // ---- 4-track tape (C10, C12, C13)

    fun selectTrack(track: Int) = _ui.update { it.copy(selectedTrack = track.coerceIn(0, TRACKS - 1)) }

    fun tapTrack(track: Int) {
        val idx = track.coerceIn(0, TRACKS - 1)
        _ui.update { it.copy(selectedTrack = idx) }
        phone.post(TapTrack(idx))
        syncFromSnapshot()
    }

    fun setTapePlaying(playing: Boolean) {
        phone.post(SetTapePlaying(playing))
        syncFromSnapshot()
        syncClockLead()
    }

    fun setOverdub(track: Int, on: Boolean) {
        phone.post(SetOverdub(track.coerceIn(0, TRACKS - 1), on))
        syncFromSnapshot()
    }

    fun undoTrack(track: Int) {
        phone.post(Undo(track.coerceIn(0, TRACKS - 1)))
        syncFromSnapshot()
    }

    fun clearTrack(track: Int) {
        if (_ui.value.kidLock) return
        phone.post(ClearTrack(track.coerceIn(0, TRACKS - 1)))
        syncFromSnapshot()
    }

    fun setTrackVolume(track: Int, volume: Float) {
        val idx = track.coerceIn(0, TRACKS - 1)
        val muted = _ui.value.tape.loops.getOrNull(idx)?.muted ?: false
        phone.post(SetTrack(idx, volume.coerceIn(0f, 1f), muted))
        syncFromSnapshot()
    }

    fun setTrackMuted(track: Int, muted: Boolean) {
        val idx = track.coerceIn(0, TRACKS - 1)
        val volume = _ui.value.tape.loops.getOrNull(idx)?.volume ?: 0.8f
        phone.post(SetTrack(idx, volume, muted))
        syncFromSnapshot()
    }

    fun setLoopBars(bars: Int) {
        phone.post(SetLoopBars(bars))
        syncFromSnapshot()
    }

    fun setTrackLength(track: Int, times: Float) {
        phone.post(SetTrackLength(track.coerceIn(0, TRACKS - 1), times))
        syncFromSnapshot()
    }

    fun setRecordSource(source: RecordSource) {
        phone.post(SetRecordSource(source))
        syncFromSnapshot()
    }

    fun setTapeStop(held: Boolean) {
        phone.post(SetTapeStop(held))
        syncFromSnapshot()
    }

    // ---- FX rack (shared Warmth processor across Tape & Sound)

    fun setFx(knob: FxKnob, value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        phone.post(SetFx(knob, clamped))
        _ui.update { it.copy(fx = it.fx + (knob to clamped), activePreset = null) }
    }

    fun applyPreset(preset: FxPreset) {
        val map = preset.knobs
        map.forEach { (knob, value) -> phone.post(SetFx(knob, value)) }
        _ui.update { it.copy(fx = map, activePreset = preset) }
    }

    // ---- Sound page, sampler, X/Y pad (C15, C16, C17, C23)

    fun selectSoundTab(tab: Int) = _ui.update { it.copy(soundTab = tab.coerceIn(0, 1)) }

    fun selectSampleSlot(slot: Int) = _ui.update { it.copy(selectedSampleSlot = slot.coerceIn(0, SLOTS - 1)) }

    fun dismissSampleNotice() = _ui.update { it.copy(sampleNotice = null) }

    fun setSampleSound(slot: Int, name: String, sound: Sound, notice: String? = null) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val edits = SampleEdits(sound)
        setSampleSlot(idx, name, edits, notice)
    }

    private fun setSampleSlot(slot: Int, name: String, edits: SampleEdits?, notice: String? = null) {
        phone.post(SetSample(slot, edits))
        _ui.update { ui ->
            val next = ui.sampleSlots.toMutableList()
            next[slot] = SampleSlotState(slot, name, edits)
            ui.copy(sampleSlots = next, selectedSampleSlot = slot, sampleNotice = notice ?: ui.sampleNotice)
        }
        syncFromSnapshot()
    }

    fun trimSample(slot: Int, from: Float, to: Float) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val cur = _ui.value.sampleSlots[idx]
        val edits = cur.edits?.trimmed(from, to) ?: return
        setSampleSlot(idx, cur.name, edits)
    }

    fun setSampleMode(slot: Int, mode: SampleMode) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val cur = _ui.value.sampleSlots[idx]
        val edits = cur.edits?.copy(mode = mode) ?: return
        setSampleSlot(idx, cur.name, edits)
    }

    fun toggleSampleReverse(slot: Int) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val cur = _ui.value.sampleSlots[idx]
        val edits = cur.edits?.copy(reversed = !cur.edits.reversed) ?: return
        setSampleSlot(idx, cur.name, edits)
    }

    fun toggleSampleNormalize(slot: Int) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val cur = _ui.value.sampleSlots[idx]
        val edits = cur.edits?.copy(normalized = !cur.edits.normalized) ?: return
        setSampleSlot(idx, cur.name, edits)
    }

    fun clearSampleSlot(slot: Int) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        setSampleSlot(idx, "Sound ${idx + 1}", null)
    }

    fun sampleOn(slot: Int, note: Int = HOME_NOTE, velocity: Int = 100) {
        phone.post(SampleOn(slot.coerceIn(0, SLOTS - 1), note, velocity))
        syncFromSnapshot()
    }

    fun sampleOff(slot: Int, note: Int = HOME_NOTE) {
        phone.post(SampleOff(slot.coerceIn(0, SLOTS - 1), note))
        syncFromSnapshot()
    }

    fun startMicSampling(slot: Int) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        val muteMonitor = captureHooks.onStartMic?.invoke(_ui.value.route) { autoSound ->
            scope.launch {
                if (autoSound != null) setSampleSound(idx, "Mic ${idx + 1}", autoSound)
                _ui.update { it.copy(sampling = SamplingState()) }
            }
        } ?: false
        val note = if (muteMonitor) "Speaker muted while listening to the mic." else null
        _ui.update {
            it.copy(
                selectedSampleSlot = idx,
                sampling = SamplingState(active = true, source = SamplingSource.MIC, slot = idx, notice = note),
            )
        }
    }

    fun beginAppSampling(slot: Int) {
        val idx = slot.coerceIn(0, SLOTS - 1)
        _ui.update {
            it.copy(
                selectedSampleSlot = idx,
                sampling = SamplingState(active = true, source = SamplingSource.APP, slot = idx),
            )
        }
    }

    fun updateAppSamplingState(seconds: Float, notice: String?) {
        _ui.update { ui ->
            if (!ui.sampling.active || ui.sampling.source != SamplingSource.APP) ui
            else ui.copy(sampling = ui.sampling.copy(seconds = seconds, notice = notice))
        }
    }

    fun onAppCaptureFinished(sound: Sound?, stoppedBySystem: Boolean) {
        val slot = _ui.value.sampling.slot
        val note = if (stoppedBySystem && sound != null) "Recording paused when the screen locked. Your sound was kept." else null
        if (sound != null) {
            setSampleSound(slot, "App ${slot + 1}", sound, notice = note)
        } else if (note != null) {
            _ui.update { it.copy(sampleNotice = note) }
        }
        _ui.update { it.copy(sampling = SamplingState()) }
    }

    fun stopSampling(keep: Boolean) {
        val cur = _ui.value.sampling
        val recorded = if (cur.source == SamplingSource.MIC) captureHooks.onStopMic?.invoke() else captureHooks.onStopApp?.invoke()
        _ui.update { it.copy(sampling = SamplingState()) }
        if (keep && recorded != null) {
            val label = if (cur.source == SamplingSource.MIC) "Mic ${cur.slot + 1}" else "App ${cur.slot + 1}"
            setSampleSound(cur.slot, label, recorded)
        }
    }

    fun applyFileDecodeResult(slot: Int, result: FileDecodeResult, displayName: String = "File ${slot + 1}") {
        when (result) {
            is FileDecodeResult.Ready -> {
                val note = result.truncatedFromSeconds?.let { "Kept the first 30 seconds of a ${it.toInt()}s file." }
                setSampleSound(slot, displayName, result.sound, notice = note)
            }
            is FileDecodeResult.Failed -> _ui.update { it.copy(sampleNotice = result.plainReason) }
            FileDecodeResult.Cancelled -> Unit
        }
    }

    fun setXyModeFm1(fm1: Boolean) {
        val hasLive = (_ui.value.link as? LinkState.Ready)?.profile?.knobs?.any { it.live } == true
        _ui.update { it.copy(xyModeFm1 = fm1 && hasLive) }
    }

    fun moveXy(x: Float, y: Float) {
        val cx = x.coerceIn(0f, 1f)
        val cy = y.coerceIn(0f, 1f)
        val ui = _ui.value
        val liveKnobs = (ui.link as? LinkState.Ready)?.profile?.knobs?.filter { it.live }.orEmpty()
        _ui.update { it.copy(xyX = cx, xyY = cy) }
        if (ui.xyModeFm1 && liveKnobs.isNotEmpty()) {
            val kX = liveKnobs.first()
            val kY = liveKnobs.getOrElse(1) { kX }
            link.perform(PlayGesture.Knob(kX.id, cx))
            if (kY.id != kX.id) link.perform(PlayGesture.Knob(kY.id, cy))
        } else {
            setFx(FxKnob.FILTER, cx)
            setFx(FxKnob.SPACE, cy)
        }
    }

    fun saveXyPreset() {
        val ui = _ui.value
        val ready = ui.link as? LinkState.Ready
        val fwKey = ready?.profile?.id?.name ?: "PHONE"
        val liveKnobs = ready?.profile?.knobs?.filter { it.live }.orEmpty()
        val xId = if (ui.xyModeFm1 && liveKnobs.isNotEmpty()) liveKnobs.first().id else FxKnob.FILTER.id
        val yId = if (ui.xyModeFm1 && liveKnobs.isNotEmpty()) liveKnobs.getOrElse(1) { liveKnobs.first() }.id else FxKnob.SPACE.id
        val existing = ui.xyPresets[fwKey].orEmpty()
        val preset = XyPreset("Set ${existing.size + 1}", xId, yId)
        val updatedMap = ui.xyPresets + (fwKey to (existing + preset))
        _ui.update { it.copy(xyPresets = updatedMap) }
        scope.launch { settings.update { it.copy(xyPresets = updatedMap) } }
    }

    fun applyXyPreset(preset: XyPreset) {
        val isFx = FxKnob.entries.any { it.id == preset.xKnobId || it.id == preset.yKnobId }
        _ui.update { it.copy(xyModeFm1 = !isFx) }
    }

    // ---- WAV export (C18)

    fun setExportRepeats(repeats: Int) {
        _ui.update { it.copy(export = it.export.copy(repeats = repeats.coerceIn(1, 8), error = null)) }
    }

    fun exportWav(title: String) {
        if (exportJob?.isActive == true) return
        val cleanTitle = title.trim().ifEmpty { "Tomo jam" }
        val ui = _ui.value
        val fxDoc = ui.fx.mapKeys { (knob, _) -> knob.id }
        _ui.update { it.copy(export = it.export.copy(running = true, error = null, exported = null)) }
        exportJob = scope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    phone.freezeTracks().use { frozen ->
                        val mix = mixdown(frozen, fxDoc, ui.bpm.toDouble(), ui.export.repeats)
                        exporter.export(cleanTitle, mix)
                    }
                }
                result.fold(
                    onSuccess = { wav -> _ui.update { it.copy(export = it.export.copy(running = false, exported = wav, error = null)) } },
                    onFailure = { err -> _ui.update { it.copy(export = it.export.copy(running = false, error = err.message ?: "Could not export WAV.")) } },
                )
            } catch (_: CancellationException) {
                _ui.update { it.copy(export = it.export.copy(running = false, exported = null, error = null)) }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _ui.update { it.copy(export = it.export.copy(running = false, exported = null)) }
    }

    // ---- sessions & last-jam (A8, C13, C18)

    fun saveSession(name: String) {
        val clean = name.trim().ifEmpty { "Untitled jam" }
        val id = sanitizeSessionId("jam-${System.currentTimeMillis()}")
        scope.launch { saveSessionToStore(id = id, name = clean, isLastJam = false) }
    }

    fun loadSession(id: String) {
        scope.launch { loadSessionFromStore(id) }
    }

    fun restoreLastJam() {
        scope.launch { loadSessionFromStore(LAST_JAM_ID) }
    }

    fun dismissLastJam() {
        scope.launch {
            withContext(ioDispatcher) { sessions.delete(LAST_JAM_ID) }
            _ui.update { it.copy(lastJamAvailable = false) }
        }
    }

    fun deleteSession(id: String) {
        if (_ui.value.kidLock) return
        scope.launch {
            val result = withContext(ioDispatcher) { sessions.delete(id) }
            if (result.isFailure) {
                _ui.update { it.copy(saveNotice = result.exceptionOrNull()?.message ?: "Could not delete that jam.") }
            }
        }
    }

    private fun autoSaveLastJam() {
        if (autoSaveJob?.isActive == true) return
        autoSaveJob = scope.launch {
            saveSessionToStore(id = LAST_JAM_ID, name = "Last jam", isLastJam = true)
        }
    }

    private suspend fun saveSessionToStore(id: String, name: String, isLastJam: Boolean) {
        val snap = phone.snapshot
        val ui = _ui.value
        val fxDoc = ui.fx.mapKeys { (knob, _) -> knob.id }
        val result = withContext(ioDispatcher) {
            phone.freezeTracks().use { frozen ->
                val pcm = mutableMapOf<String, PcmSource>()
                val tracks = frozen.tracks.map { track ->
                    val key = "track-${track.index}"
                    pcm[key] = track.source
                    TrackDoc(track.index, key, track.bars, track.bpm, track.volume, track.muted)
                }
                val samples = ui.sampleSlots.mapNotNull { slot ->
                    val edits = slot.edits ?: return@mapNotNull null
                    val key = "sample-${slot.slot}"
                    pcm[key] = edits.sound
                    SampleDoc(slot.slot, slot.name, key, edits.start, edits.end, edits.mode, edits.reversed, edits.normalized)
                }
                val doc = SessionDoc(
                    schemaVersion = 1,
                    id = id,
                    name = name,
                    savedAtEpochMs = System.currentTimeMillis(),
                    bpm = ui.bpm.toDouble(),
                    loopBars = snap.tape.loopBars,
                    tracks = tracks,
                    samples = samples,
                    fx = fxDoc,
                )
                sessions.save(doc, pcm)
            }
        }
        if (result.isSuccess) {
            if (!isLastJam) {
                withContext(ioDispatcher) { sessions.delete(LAST_JAM_ID) }
                _ui.update { it.copy(lastJamAvailable = false, saveNotice = "Saved \"$name\".") }
            }
        } else if (!isLastJam) {
            _ui.update {
                it.copy(
                    saveNotice = result.exceptionOrNull()?.message ?: "Could not save the jam. Your older saved jam is still safe.",
                )
            }
        }
    }

    private suspend fun loadSessionFromStore(id: String) {
        val loadedResult = withContext(ioDispatcher) { sessions.load(id) }
        val loaded = loadedResult.getOrNull() ?: run {
            _ui.update { it.copy(saveNotice = loadedResult.exceptionOrNull()?.message ?: "Could not open that jam.") }
            return
        }
        val doc = loaded.doc
        phone.post(SetLoopBars(doc.loopBars))
        setBpm(doc.bpm.toInt())

        val byIndex = doc.tracks.associateBy { it.index }
        val restoredSlots = MutableList(SLOTS) { SampleSlotState(it) }
        withContext(ioDispatcher) {
            for (i in 0 until TRACKS) {
                val track = byIndex[i]
                val pcm = track?.pcm?.let { loaded.pcm[it] }
                phone.loadTrack(
                    index = i,
                    source = pcm,
                    bars = track?.bars ?: doc.loopBars,
                    bpm = track?.recordedBpm ?: doc.bpm,
                    volume = track?.volume ?: 0.8f,
                    muted = track?.muted ?: false,
                    times = 1f,
                    hasPhone = pcm != null,
                    hasFm1 = false,
                )
            }
            for (slot in 0 until SLOTS) {
                val sampleDoc = doc.samples.firstOrNull { it.slot == slot }
                val sound = sampleDoc?.let { loaded.pcm[it.pcm] }?.let(Sound::of)
                if (sampleDoc != null && sound != null) {
                    val start = sampleDoc.startFrame.coerceIn(0, (sound.frames - 1).coerceAtLeast(0))
                    val end = sampleDoc.endFrame.coerceIn(start + 1, sound.frames.coerceAtLeast(start + 1))
                    val edits = SampleEdits(sound, start, end, sampleDoc.mode, sampleDoc.reversed, sampleDoc.normalized)
                    phone.post(SetSample(slot, edits))
                    restoredSlots[slot] = SampleSlotState(slot, sampleDoc.name, edits)
                } else {
                    phone.post(SetSample(slot, null))
                }
            }
        }
        val restoredFx = FxKnob.entries.associateWith { knob ->
            (doc.fx[knob.id] ?: knob.start).coerceIn(0f, 1f)
        }
        restoredFx.forEach { (knob, value) -> phone.post(SetFx(knob, value)) }
        _ui.update {
            it.copy(
                fx = restoredFx,
                sampleSlots = restoredSlots,
                activePreset = null,
                tempoWarnedThisJam = false,
                tempoWarnPendingBpm = null,
                lastJamAvailable = if (id == LAST_JAM_ID) false else it.lastJamAvailable,
                saveNotice = "Opened \"${doc.name}\".",
            )
        }
        lastSeenTapeChanges = phone.snapshot.tape.changes
        syncFromSnapshot()
    }

    // ---- snapshot sync

    /** Reads the latest engine snapshot into UI state and triggers auto-save when a recording completes. */
    fun syncFromSnapshot() {
        val snap = phone.snapshot
        val prevChanges = lastSeenTapeChanges
        val newChanges = snap.tape.changes
        lastSeenTapeChanges = newChanges

        _ui.update { current ->
            current.copy(
                tape = snap.tape,
                soundsPlaying = snap.soundsPlaying,
                tempoWarnedThisJam = if (!snap.tape.hasLoops) false else current.tempoWarnedThisJam,
                tempoWarnPendingBpm = if (!snap.tape.hasLoops) null else current.tempoWarnPendingBpm,
            )
        }
        if (newChanges > prevChanges && snap.tape.hasLoops) {
            autoSaveLastJam()
        }
        syncClockLead()
        updatePolling()
    }

    private fun needsPolling(): Boolean {
        val ui = _ui.value
        val tapeActive = ui.tape.playing || ui.tape.loops.any {
            it.state == LoopState.WAITING || it.state == LoopState.RECORDING || it.state == LoopState.SAVING
        }
        return audioRunning && (tapeActive || ui.clockMode == ClockMode.FOLLOW || (ui.fm1Ready && beatIsOn))
    }

    private fun updatePolling() {
        if (needsPolling()) {
            if (pollJob?.isActive != true) {
                pollJob = scope.launch {
                    while (true) {
                        delay(POLL_MS)
                        syncFromSnapshot()
                    }
                }
            }
        } else {
            pollJob?.cancel()
            pollJob = null
        }
    }

    // ---- the phone's own sound

    /** Picks what the phone sounds like and plays a little of it. */
    fun setSound(sound: SoundCharacter) {
        useSound(sound)
        scope.launch { settings.update { it.copy(previewSound = sound.name) } }
        taste?.cancel()
        play.hearChord()
        taste = scope.launch {
            delay(TASTE_MS)
            play.endHearChord()
        }
    }

    private fun useSound(sound: SoundCharacter) {
        soundKnown = true
        _ui.update { it.copy(sound = sound) }
        phone.setSound(sound)
    }

    // ---- Kid Lock

    fun lock() {
        play.setHold(false)
        play.setMinor(false)
        play.setSeventh(false)
        _ui.update { it.copy(kidLock = true, sheet = null, page = AppPage.PLAY) }
    }

    fun unlock() {
        play.letGo(keepBeat = true)
        _ui.update { it.copy(kidLock = false, sheet = if (it.link is LinkState.AskWhichFirmware) Sheet.FIRMWARE else null) }
    }

    private val PlayGesture.starts: Boolean
        get() = when (this) {
            is PlayGesture.PlayChord -> chord != null
            is PlayGesture.Pad -> velocity > 0
            is PlayGesture.Strum, is PlayGesture.Drum -> true
            is PlayGesture.Rhythm -> playing
            else -> false
        }

    companion object {
        const val LAST_JAM_ID = "last-jam"
        const val DEFAULT_SPEAKER_TRIM_MS = 22
        const val MELODEE_HIDDEN_USB_MS = 11.6
        const val MIN_TRIM_MS = -80
        const val MAX_TRIM_MS = 80
        const val CALIBRATION_TAPS = 8
        private const val TASTE_MS = 900L
        private const val POLL_MS = 50L
    }
}

private fun sanitizeSessionId(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9_-]"), "-").take(64).trimStart('-').ifEmpty { "jam" }

fun signedMs(ms: Int): String = if (ms >= 0) "+$ms ms" else "$ms ms"

fun routeName(route: OutputRoute): String = when (route) {
    OutputRoute.SPEAKER -> "Phone speaker"
    OutputRoute.FM1_RETURN -> "FM-1 speaker"
    OutputRoute.BLUETOOTH -> "Bluetooth"
    OutputRoute.OTHER -> "Headphones"
}
