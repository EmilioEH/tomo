package com.emilioeh.tomo

import kotlinx.coroutines.withContext
import com.emilioeh.tomo.contracts.RecordingDoc
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.PartPlayer
import com.emilioeh.tomo.groove.NothingKept
import com.emilioeh.tomo.groove.OwnSounds
import com.emilioeh.tomo.groove.KitModel
import com.emilioeh.tomo.audio.tape.LoopState
import com.emilioeh.tomo.audio.Follow
import com.emilioeh.tomo.audio.SetDelays
import com.emilioeh.tomo.audio.SetMonitor
import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.audio.SyncBarOne
import com.emilioeh.tomo.audio.check.tapAlong
import com.emilioeh.tomo.audio.fx.levelOf
import com.emilioeh.tomo.audio.groove.PartMidiSender
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.KeyRouter
import com.emilioeh.tomo.audio.tape.EVERYTHING
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.audio.tape.SetOnly
import com.emilioeh.tomo.audio.tape.SetTrack
import com.emilioeh.tomo.audio.tape.SetWholeLevel
import com.emilioeh.tomo.audio.tape.StartJam
import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.contracts.PlayTarget
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.CaptureStatus
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.data.audio.Instruments
import com.emilioeh.tomo.data.audio.SoundCatcher
import com.emilioeh.tomo.fxsample.MovesModel
import com.emilioeh.tomo.fxsample.SoundModel
import com.emilioeh.tomo.groove.GrooveModel
import com.emilioeh.tomo.groove.Moment
import com.emilioeh.tomo.play.PlayModel
import com.emilioeh.tomo.tape.Heard
import com.emilioeh.tomo.tape.JamKeeper
import com.emilioeh.tomo.tape.PerformanceFiles
import com.emilioeh.tomo.tape.Performances
import com.emilioeh.tomo.tape.TapeModel
import com.emilioeh.tomo.live.LiveModel
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.being.Being
import com.emilioeh.tomo.ui.being.Dance
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What can slide in over a page. */
enum class Sheet { SETUP, DEVICE, FIRMWARE, OUTPUT, LINE_UP, XY, RENAME, RENAME_TRACK, KEEP_SOUND, RENAME_KEPT }

/** What lies over a page, or beside it on the open screen. The bar stays. */
enum class Over { MIXER, /** All settings of the chosen track, in a sheet. */ TRACK, ADD, /** What the song is: key, chords, tempo and length. */ SONG, /** All of the page, see [com.emilioeh.tomo.live]. */ LIVE }

/** What he sees of a track's settings. */
enum class TrackTab { MIX, SOUND, EFFECTS, TIMING, TRACK }

/** What the red button begins with: a take, which keeps the sliders that he moves during it too, or only those where he has no pads. */
enum class Catches { NOTES, MOVES }

/** How far lining up recordings has come. */
data class LineUp(val taps: Int = 0, val trimMs: Int? = null, val failed: Boolean = false) {
    companion object { const val TAPS = 8 }
}

/** What the mixer turns besides the tracks. .8 leaves a sound as it is. */
data class Levels(val whole: Float = LEVEL) {
    companion object { const val LEVEL = .8f }
}

/** The song he is in now, saved or not. */
const val THIS_SONG = ""

data class TomoUi(
    val page: Page = Page.PLAY,
    val link: LinkState = LinkState.Unplugged,
    /** As it is shown. */
    val bpm: Int = 96,
    /** As it is. A tempo that he played is hardly ever a whole number. */
    val tempo: Double = bpm.toDouble(),
    val metronome: Boolean = false,
    /** Something keeps a beat: the click, the drums or the loops. */
    val beatRuns: Boolean = false,
    /** What the phone sounds like when it plays by itself. */
    val sound: SoundCharacter = SoundCharacter.SOFT_PIANO,
    val kidLock: Boolean = false,
    /** Tomo fills the screen, over every page. The pages stay as they are. */
    val tomoBig: Boolean = false,
    val sheet: Sheet? = null,
    /** He put the row with the tracks away. */
    val tracksHidden: Boolean = false,
    /** He has not been in Live yet, and has not closed the line that tells him how to get there. */
    val liveTip: Boolean = false,
    /** On the page of songs, the one he looks at: [THIS_SONG] is the one he is in. Null is the list, and where there is room for both, his own. */
    val song: String? = null,
    /** All recordings, whatever song they are of. */
    val recordings: Boolean = false,
    /** What he calls himself. */
    val artist: String = "",
    val over: Over? = null,
    val trackTab: TrackTab = TrackTab.MIX,
    /** The list of sounds hangs open from the button with the name of the one the track has. */
    val picksSound: Boolean = false,
    /** Which drum he shapes, from 1. 0 is all of them. */
    val trackDrum: Int = 0,
    /** The list of chord progressions is open on the song's page. */
    val picksChords: Boolean = false,
    /** He came to a track's options from the mixer, and goes back there. */
    val fromMixer: Boolean = false,
    val levels: Levels = Levels(),
    val route: OutputRoute? = null,
    /** Where he wants the sound, and what is there. */
    val output: OutputRoute = OutputRoute.SPEAKER,
    val outputs: Set<OutputRoute> = setOf(OutputRoute.SPEAKER),
    /** The FM-1's sound also comes out of the phone. */
    val monitor: Boolean = false,
    /** The FM-1 leads and Tomo follows its beat. */
    val follow: Boolean = false,
    /** Its beat is coming in. */
    val fm1Beat: BeatClock? = null,
    /** The FM-1's keys play his own sounds. */
    val keysPlaySounds: Boolean = false,
    val capture: CaptureStatus = CaptureStatus(),
    /** A new tempo that waits for his yes, because it changes how his loops sound. */
    val askedBpm: Int? = null,
    val lineUp: LineUp? = null,
    /** For each output, what he lined up. */
    val trims: Map<OutputRoute, Int> = emptyMap(),
    /** Something he should know, once. */
    val message: String? = null,
    private val clockTipSeen: Boolean = false,
    private val phoneProblem: String? = null,
    private val phoneNeedsATap: Boolean = false,
    private val chipInSettings: String = TomoSettings().flashChip,
) {
    val profile: FirmwareProfile? get() = (link as? LinkState.Ready)?.profile
    val fm1Ready: Boolean get() = link is LinkState.Ready
    val mixer: Boolean get() = over == Over.MIXER
    val live: Boolean get() = over == Over.LIVE

    /** The settings of the chosen track are open. */
    val track: Boolean get() = over == Over.TRACK
    val adds: Boolean get() = over == Over.ADD
    /** What the song is lies over the page. */
    val setsSong: Boolean get() = over == Over.SONG

    /** The mixer, also under a track's settings that he opened from there. */
    val mixes: Boolean get() = mixer || track && fromMixer

    /** With an FM-1 the phone may have nothing to play, so he can play along with music from another app. */
    private val phoneMatters get() = !fm1Ready || metronome || beatRuns || monitor

    /** Why he hears nothing, in plain words. */
    val soundProblem: String? get() = phoneProblem.takeIf { phoneMatters }
    val soundNeedsATap: Boolean get() = phoneNeedsATap && phoneMatters

    /** With a track's settings open, the pads on Play still play. Elsewhere only sliders are on the screen. */
    val catches: Catches get() = when {
        over == Over.TRACK && page == Page.PLAY && !fromMixer -> Catches.NOTES
        over == Over.TRACK || over == Over.MIXER -> Catches.MOVES
        else -> Catches.NOTES
    }

    /** With no FM-1, the phone has chords and strings. */
    val surface: PlaySurface get() = profile?.playSurface ?: PlaySurface.CHORDS_AND_RIBBON

    /** Only ever says where the name comes from. No firmware reports the chip reliably, so it never warns. */
    val badge: String
        get() = when (link) {
            is LinkState.Ready -> if (link.chipSource == ChipSource.REPORTED) "${link.chip} (said by the FM-1)" else "${link.chip} (set by you)"
            else -> "$chipInSettings (set by you)"
        }

    val chip: String get() = (link as? LinkState.Ready)?.chip ?: chipInSettings

    /** The phone cannot send its own sound back into the FM-1 and hear the FM-1 at the same time. */
    val mayMonitor: Boolean get() = fm1Ready && output != OutputRoute.FM1_RETURN && output != OutputRoute.BLUETOOTH
    val mayPlayThroughFm1: Boolean get() = profile?.canPlayPhoneAudio == true && OutputRoute.FM1_RETURN in outputs

    /** Only Melodee keeps its own beat unless he tells it to follow. */
    val clockTip: String? get() = profile?.takeIf { it.id == FirmwareId.MELODEE && !follow && !clockTipSeen }?.tips?.get("CLK")

    /** Why the FM-1's own sound cannot be recorded, if it cannot. */
    val deafTo: String? get() = capture.missing.takeIf { fm1Ready && capture.owner == CaptureOwner.USB_FM1 }
}

/** Everything the screens show and do. It lives as long as the app, so folding never disturbs it. Main thread only. */
class TomoModel(
    private val link: Fm1Link,
    val phone: PhoneSound,
    private val settings: SettingsStore,
    private val audio: AudioHost,
    private val restartSound: () -> Unit,
    private val scope: CoroutineScope,
    sessions: SessionStore,
    exporter: WavExporter? = null,
    private val nanos: () -> Long = System::nanoTime,
    private val work: CoroutineDispatcher = Dispatchers.Default,
    instruments: Instruments = Instruments { false },
    /** The picture that goes along inside a file. */
    cover: (RecordingDoc) -> ByteArray? = { null },
    /** Where performances are kept. Without a place there are none. */
    performanceFiles: PerformanceFiles? = null,
    /** Where the sounds are that he keeps for any song. */
    ownSounds: OwnSoundStore = NothingKept,
    private val tips: TipsSeen = TipsInMemory(),
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _ui = MutableStateFlow(TomoUi(liveTip = !tips.live))
    val ui: StateFlow<TomoUi> = _ui
    val readout: StateFlow<Fm1Readout> = link.readout

    private val router = PlayRouter(link, phone) { onSwitch(it) }

    val tape = TapeModel(phone)

    /** Touching a pad is also the tap that brings back sound a call took away. */
    val play = PlayModel(object : PlayTarget {
        override fun perform(gesture: PlayGesture): Boolean {
            if (_ui.value.soundNeedsATap && gesture.starts) restartSound()
            return router.perform(gesture).also { if (it) tape.played(gesture); if (it && router.toFm1) danceTo(gesture) }
        }
    })

    private val partMidi = PartMidiSender(link)
    private val _moments = MutableSharedFlow<Moment>(extraBufferCapacity = 8)

    /** What Tomo in the corner reacts to, as it happens. */
    val moments: SharedFlow<Moment> = _moments
    private fun happened(what: Moment) { _moments.tryEmit(what) }

    /** Tomo itself. It lives as long as the app, so folding never interrupts it. */
    val being = Being()

    /** Its ears. */
    val dance = Dance(being)

    /** Tomo over the whole screen. Nothing in the app leads there now that a tap on Tomo opens Live. */
    fun showTomo(big: Boolean) = _ui.update { it.copy(tomoBig = big && !it.kidLock) }

    /** Where Tomo hears the FM-1 itself, that says more than what was sent to it. */
    val fm1IsHeard: Boolean get() = phone.now.fm1Heard
    private fun toldFm1(kind: GroovePart, low: Boolean = false) { if (!fm1IsHeard) dance.told(kind, low) }

    private val packs = Packs(instruments, scope, inUse = { groove.state.value.parts.flatMap(groove::soundsOf).mapNotNull { it.pack } }) {
        tell("Those recordings didn't open, so a simpler sound plays instead.")
    }

    /** The notes of all parts. */
    val groove: GrooveModel = GrooveModel(
        phone, tape, scope,
        lateMs = ::trimNow,
        click = ::clickForATake,
        wake = { if (_ui.value.soundNeedsATap) restartSound() },
        fetch = packs::fetch,
        onKeep = { jams.keepSoon() },
        fm1Channels = { _ui.value.profile?.partChannels.orEmpty() },
        sendFm1Note = { part, note, velocity, atNanos ->
            if (velocity > 0) toldFm1(groove.state.value.kind(part), low = note == DrumVoice.KICK.note)
            link.playPartNote(part, note, velocity, atNanos)
        },
        onFm1Score = partMidi::setScore,
        onFm1Part = partMidi::setFm1Part,
        onQueueSwap = { atBeat, scores ->
            if (scores == null) partMidi.cancelSwap() else partMidi.queueSwap(atBeat, scores)
        },
        onReleaseFm1Part = partMidi::releasePart,
        soundName = { slot -> sound.state.value.sounds[slot]?.name },
        soundDown = { finger, slot, key -> sound.down(finger, slot, key) },
        soundUp = { finger -> sound.up(finger) },
        pickedSound = { sound.state.value.chosen },
        onMoment = ::happened,
        onAdded = { sound.clearTrackFx(it.ordinal); own.forget(it) },
        hisToLead = { !beatIsOn && !_ui.value.follow },
        onTempo = ::playedTempo,
        work = work,
    )

    private val moves = MovesModel(phone, heardBeat = { groove.heardBeat() }, start = { if (groove.canPlay(phone.now.tape)) phone.post(StartJam(countIn = false)) }, onKeep = { jams.keepSoon() })

    val sound: SoundModel = SoundModel(
        phone, SoundCatcher(audio), settings, scope,
        turnFm1Knob = { id, position -> link.perform(PlayGesture.Knob(id, position)) },
        hush = ::hush,
        unhush = ::unhush,
        onPlayed = {
            if (_ui.value.soundNeedsATap) restartSound()
            tape.mark(Heard.SOUNDS)
        },
        onKeep = { jams.keepSoon() },
        moves = moves,
        work = work,
    )

    /** The sounds he makes himself. */
    val own = OwnSounds(groove, sound, ownSounds, scope, ::tell, work = work)

    /** Drum by drum, a kit of his own. */
    val kit = KitModel(groove, scope, work, packs::fetch) { sound.state.value.sounds }

    init {
        partMidi.moved = { track -> moves.now(levelOf(track)) }
    }

    val jams: JamKeeper = JamKeeper(
        phone, tape, groove, sound, sessions, keepMix = { performances.keepMix(it) }, scope,
        bpm = { _ui.value.tempo },
        useBpm = ::openedWithBpm,
        useKey = { play.setKey(it); groove.useKey(it) },
        isMetronomeOn = { _ui.value.metronome },
        setMetronome = ::setMetronome,
        levels = { _ui.value.levels },
        useLevels = ::useLevels,
        onMoment = ::happened,
        onOpen = { own.forget(); kit.forget() },
        work = work,
    )

    /** What he does while it plays, to share. */
    val performances = Performances(
        phone, performanceFiles, exporter, scope,
        hush = { groove.rest(); tape.pause(); setMetronome(false) },
        onKept = { if (!_ui.value.kidLock) { openPage(Page.SONGS); showSong(THIS_SONG) } },
        song = { jams.aboutNow() },
        nameOfSong = { id -> jams.state.value.run { if (open?.id == id) open.name else saved.firstOrNull { it.id == id }?.name } },
        artist = { _ui.value.artist },
        cover = cover,
        io = io,
    )

    private val keys = KeyRouter(phone::post)
    private val taps = TapTempo()
    private var soundKnown = false
    private var partMidiTicker: Job? = null
    private var bluetoothTold = false

    /** The headphones that were there the last time anything changed. */
    private var earsBefore = emptySet<OutputRoute>()

    /** Where the sound goes once nothing is being recorded any more. */
    private var waitingOutput: OutputRoute? = null

    private val partKeyInput = object : Fm1KeyListener {
        override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
            if (_ui.value.keysPlaySounds) return
            scope.launch { groove.onFm1Key(channel, note, velocity, nanos, mayPick = !_ui.value.kidLock) }
        }

        override fun onReleaseAll() {
            scope.launch { groove.onFm1KeysReleased() }
        }
    }

    /** Whether the pads show what the other tracks play. It stays as he leaves it. */
    fun showOthers(on: Boolean) {
        tips.others = on
        groove.setMarks(on)
    }

    init {
        groove.setMarks(tips.others)
        phone.setTempo(_ui.value.tempo)
        link.partKeyListener = partKeyInput
        fun follow(work: suspend () -> Unit) = scope.launch(start = CoroutineStart.UNDISPATCHED) { work() }
        follow {
            settings.settings.collect { saved ->
                _ui.update { it.copy(chipInSettings = saved.flashChip, trims = saved.delayTrimMs, tracksHidden = saved.tracksHidden, artist = saved.artist) }
                sound.useXySets(saved.xyPresets)
                useDelays()
                if (!soundKnown) {
                    useSound(SoundCharacter.named(saved.previewSound))
                    groove.startWith(PartSound.named(GroovePart.RHYTHM, saved.previewSound))
                }
            }
        }
        follow { audio.status.collect(::onAudio) }
        follow { link.state.collect(::onLink) }
        follow { router.follow() }
        follow { play.state.map { it.rhythm }.distinctUntilChanged().collect { runBeatIfNeeded() } }
        follow { play.state.map { it.key }.distinctUntilChanged().collect(groove::useKey) }
        follow { sound.state.map { ui -> ui.sounds.map { it?.name } }.distinctUntilChanged().collect(groove::useSounds) }
        follow { sound.state.map { it.chosen }.distinctUntilChanged().collect { keys.slot = it } }
        follow { ui.map { it.over }.distinctUntilChanged().collect { if (it != Over.MIXER && it != Over.TRACK && !movesGoWithTake) moves.record(false) } }
    }

    private fun onLink(state: LinkState) {
        val before = _ui.value
        _ui.update {
            it.copy(
                link = state,
                sheet = when {
                    state is LinkState.AskWhichFirmware && it.link !is LinkState.AskWhichFirmware && !it.kidLock -> Sheet.FIRMWARE
                    state !is LinkState.AskWhichFirmware && it.sheet == Sheet.FIRMWARE -> null
                    else -> it.sheet
                },
            )
        }
        val profile = (state as? LinkState.Ready)?.profile
        if (profile?.id == before.profile?.id) return
        partMidi.resetSession()
        partMidi.setChannels(profile?.partChannels.orEmpty())
        groove.onLinkChanged()
        sound.useFirmware(profile)
        useDelays()
        if (profile == null) {
            setMonitor(false)
            if (before.follow) setFollow(false)
            letKeysPlaySounds(false)
        }
    }

    private fun onSwitch(ready: LinkState.Ready?) {
        play.forget()
        play.stringsAreNotes = ready != null && ready.profile.playSurface != PlaySurface.CHORDS_AND_RIBBON
    }

    private fun onAudio(now: HostStatus) {
        val movedTo = now.wanted != _ui.value.output
        _ui.update {
            it.copy(
                route = now.route, output = now.wanted, outputs = now.outputs, capture = now.capture,
                phoneProblem = now.stoppedReason ?: now.mutedReason, phoneNeedsATap = now.stoppedReason != null,
            )
        }
        if (movedTo) useDelays()
        // A call or lost headphones end the music, and what he played so far is kept.
        if (now.stoppedReason != null || now.lostOutput != null) performances.stop()
        val ears = now.outputs intersect FOR_EARS
        val came = FOR_EARS.firstOrNull { it in ears - earsBefore }
        earsBefore = ears
        if (waitingOutput?.let { it in now.outputs } == false) waitingOutput = null
        val lost = now.lostOutput ?: return when {
            // It went while Tomo was closed, so there was no music to stop.
            !now.running && now.wanted !in now.outputs -> audio.useOutput(came ?: ears.firstOrNull() ?: OutputRoute.SPEAKER)
            // Like in every music app. Whoever sent the sound to the FM-1 meant that, and picking the speaker holds until something new comes.
            came != null && came != now.wanted && now.wanted != OutputRoute.FM1_RETURN -> moveSound(came)
            else -> Unit
        }
        // Never blast out of the speaker what was meant for his ears or for the FM-1.
        groove.rest()
        tape.pause()
        setMetronome(false)
        play.letGo()
        setMonitor(false)
        val next = FOR_EARS.firstOrNull { it in ears } ?: OutputRoute.SPEAKER
        audio.useOutput(next)
        tell("${lost.inWords().replaceFirstChar(Char::uppercase)} is gone, so Tomo stopped the music. " + if (next == OutputRoute.SPEAKER) "The phone's speaker is on again." else "It comes out of ${next.inWords()} now.")
    }

    // ---- many times a second

    private var seenChanges = phone.now.tape.changes
    private var leadsFm1 = false
    private var toldFm1At = 0L

    /** Looks at how the sound is now. Nothing waits for it, so it may come late. */
    fun look() {
        val now = phone.now
        tape.look(now.tape)
        groove.look(now.tape)
        partMidi.advance(nanos(), now, trimNow() * 1_000_000L)
        syncPartMidiTicker(now.tape.playing && groove.hasActiveFm1Parts)
        if (movesGoWithTake && !groove.isRecording) {
            movesGoWithTake = false
            moves.record(false)
        }
        moves.look()
        if (now.tape.playing) performances.stopHearing()
        waitingOutput?.let { if (!takesSomething) moveSound(it) }
        sound.look()
        if (now.clock.running != _ui.value.beatRuns) _ui.update { it.copy(beatRuns = now.clock.running) }
        if (now.tape.changes != seenChanges) {
            seenChanges = now.tape.changes
            jams.keepSoon()
        }
        if (_ui.value.follow) followFm1() else leadFm1(now.clock.takeIf { now.tape.playing && _ui.value.fm1Ready }, now.tape.zeroBeat)
    }

    private fun syncPartMidiTicker(wanted: Boolean) {
        if (wanted && partMidiTicker?.isActive != true) {
            partMidiTicker = scope.launch {
                while (phone.now.tape.playing && groove.hasActiveFm1Parts) {
                    delay(PART_MIDI_TICK_MS)
                    partMidi.advance(nanos(), phone.now, trimNow() * 1_000_000L)
                }
            }
        } else if (!wanted) {
            partMidiTicker?.cancel()
            partMidiTicker = null
        }
    }

    /** The FM-1 starts, stops and keeps time with the loops. */
    private fun leadFm1(clock: BeatClock?, zeroBeat: Double) {
        if (clock == null) {
            if (leadsFm1) link.driveClock(null)
            leadsFm1 = false
            return
        }
        val at = nanos()
        if (leadsFm1 && at - toldFm1At < TELL_FM1_NANOS) return
        leadsFm1 = true
        toldFm1At = at
        link.driveClock(clock.copy(barOneNanos = clock.barOneNanos + (zeroBeat * 60e9 / clock.bpm).toLong()))
    }

    private fun followFm1() {
        val clock = link.externalClock.value
        val before = _ui.value.fm1Beat
        if (clock != null) {
            phone.post(Follow(clock))
        } else if (before != null) {
            phone.post(Follow(before.copy(running = false))) // the loops stop, and a recording is kept
        }
        if (clock != before) {
            val bpm = clock?.bpm?.roundToInt()?.coerceIn(SLOWEST_BPM, FASTEST_BPM)
            _ui.update { it.copy(fm1Beat = clock, bpm = bpm ?: it.bpm, tempo = bpm?.toDouble() ?: it.tempo) }
        }
    }

    // ---- pages

    fun openPage(page: Page) {
        if (_ui.value.kidLock) return
        sound.letGo()
        groove.letGo() // a take goes on
        groove.showSteps(page == Page.ARRANGE)
        // What he taps there can go into the jam, unless something else is being recorded.
        if (page == Page.SAMPLE && !groove.isRecording && groove.state.value.kind(groove.part) != GroovePart.SAMPLES) groove.choose(GroovePart.SAMPLES)
        _ui.update { it.copy(page = page, sheet = null, over = null, picksChords = false, fromMixer = false, askedBpm = null) }
    }

    // ---- the bar and the mixer, the same on every page

    private var movesGoWithTake = false

    /** The one red button. It ends whatever is being kept, and otherwise begins to keep what he can see: [what]. */
    fun record(what: Catches, nanos: Long) {
        val moving = moves.state.value.recording
        if (groove.isRecording) {
            moves.record(false)
            groove.record(nanos)
            return
        }
        if (moving) return moves.record(false)
        val inSong = groove.state.value.songOn
        if (inSong && what == Catches.NOTES && ui.value.over == null) return tell("Your song plays now. Tap a part on Arrange to record into that one.")
        if (what == Catches.MOVES || inSong) {
            if (groove.canPlay(phone.now.tape)) moves.record(true) else tell("Put something in a track first. Then the red button keeps what you do with the sliders.")
            return
        }
        // What he plays now is on the pads, and not where the song is set up.
        if (ui.value.setsSong) closeOver()
        groove.record(nanos)
        // A slider that he moves during the take is kept with it, wherever he opens that.
        movesGoWithTake = true
        moves.record(true, starts = false)
    }

    /** Everything he does from now on is kept as one piece of music, until he ends it. The mixer is where he brings tracks in and out. */
    fun perform() {
        closeSheet()
        if (_ui.value.page == Page.SONGS) openPage(Page.PLAY)
        showMixer(true)
        performances.start()
    }

    // ---- Live

    /** His tracks as big shapes, over whatever page he is on. */
    val live by lazy { LiveModel(phone, groove, moves) { jams.keepSoon() } }

    fun showLive() {
        if (_ui.value.kidLock) return
        _ui.update { it.copy(over = Over.LIVE, sheet = null, fromMixer = false) }
        hideLiveTip()
    }

    /** He knows it now, so it is never said again. */
    fun hideLiveTip() {
        if (!_ui.value.liveTip) return
        tips.live = true
        _ui.update { it.copy(liveTip = false) }
    }

    /** The same recording as [perform], from the shapes. */
    fun performLive() = performances.start()

    fun showMixer(on: Boolean) = _ui.update { it.copy(over = Over.MIXER.takeIf { on }, picksChords = false, fromMixer = false) }

    /** All settings of a track, in one sheet. Where it stands in the mix comes first. */
    fun openTrack(part: GroovePart, tab: TrackTab = TrackTab.MIX, drum: Int = 0) {
        if (_ui.value.kidLock) return
        groove.choose(part)
        kit.close()
        _ui.update { it.copy(over = Over.TRACK, trackTab = tab, trackDrum = drum, picksSound = false, fromMixer = it.over == Over.MIXER || it.fromMixer && it.over == Over.TRACK) }
    }

    /** He held a track. Holding the one whose settings are open changes nothing. */
    fun holdTrack(part: GroovePart) { if (!_ui.value.track || part != groove.part) openTrack(part, if (_ui.value.track) _ui.value.trackTab else TrackTab.MIX) }

    fun showTrackTab(tab: TrackTab) { kit.close(); _ui.update { it.copy(trackTab = tab, picksSound = false) } }
    fun pickSound(on: Boolean) { kit.close(); _ui.update { it.copy(picksSound = on) } }
    fun shapeDrum(drum: Int) = _ui.update { it.copy(trackDrum = drum) }

    /** What the whole song is, or the list of chord progressions for it. */
    fun openSong(chords: Boolean = false) = _ui.update { if (it.kidLock) it else it.copy(over = Over.SONG, picksChords = chords, fromMixer = false, askedBpm = null) }

    /** Which kinds of track he can add. */
    fun openAdd() = _ui.update { it.copy(over = Over.ADD, fromMixer = false) }

    fun addTrack(like: GroovePart) {
        groove.add(like)
        closeOver()
    }

    /** One more like [from], with all that belongs to it. He goes on in the copy, where he can change its sound at once. */
    fun copyTrack(from: GroovePart = groove.part) {
        val before = groove.state.value
        if (!before.canAdd) return tell("All eight places are taken. Take out a track that you added, and there's room for a copy.")
        val loop = phone.now.tape.loops[from.ordinal]
        if (loop.overdub || loop.state == LoopState.RECORDING || loop.state == LoopState.WAITING && loop.firstSeconds == null || loop.state == LoopState.SAVING) return tell("${before.name(from)} is still recording. Stop that first, then copy it.")
        val to = groove.copyTrack(from) ?: return
        phone.post(SetTrack(to.ordinal, loop.volume, loop.muted))
        sound.copyTrackFx(from.ordinal, to.ordinal)
        if (loop.bars > 0) copyLoop(from.ordinal, to.ordinal)
        groove.choose(to)
        _ui.update { it.copy(over = Over.TRACK) }
        happened(Moment.TOOK)
        val fm1 = if (before.of(from).player == PartPlayer.FM1) " The phone plays it, because the FM-1 has only four tracks." else ""
        tell("${groove.state.value.name(to)} is a copy of ${before.name(from)}. Each goes its own way.$fm1")
    }

    /** What was heard on it goes along, once the sound is there. */
    private fun copyLoop(from: Int, to: Int) {
        val heard = tape.state.value.heard[from]
        scope.launch {
            // It can be turned away when much is on its way to the sound at once.
            var tries = 0
            while (!withContext(work) { phone.copyTrack(from, to) }) {
                if (++tries == 20) return@launch tell("${groove.state.value.name(GroovePart.entries[to])} has no recording: that could not be copied. Take it out and copy the track again.")
                delay(50)
            }
            for (wait in 1..50) if (phone.now.tape.loops[to].bars == 0) delay(20)
            tape.look(phone.now.tape)
            tape.setHeard(tape.state.value.heard.toMutableList().also { it[to] = heard })
            jams.keepSoon()
        }
    }

    fun removeTrack(part: GroovePart) {
        groove.removeTrack(part)
        own.forget(part)
        sound.clearTrackFx(part.ordinal)
        closeOver()
    }

    fun closeOver() {
        kit.close()
        _ui.update { it.copy(over = Over.MIXER.takeIf { _ -> it.over == Over.TRACK && it.fromMixer }, fromMixer = false, picksSound = false, picksChords = false, askedBpm = null) }
    }

    // ---- his songs

    fun showSong(id: String?) {
        performances.stopHearing()
        _ui.update { it.copy(song = id) }
    }

    fun showRecordings(on: Boolean) = _ui.update { it.copy(recordings = on, song = null) }

    /** He goes on with it, right where he plays. */
    fun jamOn(id: String) = jams.open(id) { _ui.update { it.copy(song = null) }; openPage(Page.PLAY) }

    /** Plays a song from the list, or pauses the one that plays. */
    fun hearSong(id: String) {
        performances.stopHearing()
        if (jams.state.value.open?.id == id) return groove.playOrPause()
        jams.open(id, tells = true) { groove.playOrPause() }
    }

    fun startSong() {
        jams.startNew()
        _ui.update { it.copy(song = THIS_SONG) }
    }

    /** A song goes, and with [recordings] what he made of it, too. */
    fun deleteSong(id: String, recordings: Boolean) {
        if (recordings) performances.delete(performances.ofSong(id).map { it.id })
        jams.delete(id)
        _ui.update { it.copy(song = null) }
    }

    /** His own name, for every song that has no other. */
    fun setArtist(name: String) {
        val clean = name.replace(Regex("\\s+"), " ").trim().take(JamKeeper.MOST_NAME)
        scope.launch { settings.update { it.copy(artist = clean) } }
    }

    /** Taps on the row: the first picks a part, and one on the picked part opens its settings, or closes them. */
    fun tapPart(part: GroovePart) = when {
        part != groove.part -> {
            groove.choose(part)
            _ui.update { it.copy(picksSound = false) }
            if (_ui.value.over == Over.ADD) closeOver() else Unit
        }
        _ui.value.over == Over.TRACK -> closeOver()
        else -> openTrack(part)
    }

    /** The row with the tracks. He finds it the way he left it. */
    fun showTracks(on: Boolean) {
        _ui.update { it.copy(tracksHidden = !on) }
        scope.launch { settings.update { it.copy(tracksHidden = !on) } }
    }

    /** The chosen part's loudness, or any other part's. */
    fun setPartVolume(part: GroovePart, volume: Float) {
        phone.post(SetTrack(part.ordinal, volume, phone.now.tape.loops[part.ordinal].muted))
        jams.keepSoon()
    }

    /** Only this one is heard, or all again. */
    fun setOnly(what: Int) = phone.post(SetOnly(if (phone.now.tape.only == what) EVERYTHING else what))

    fun setLevels(levels: Levels) {
        useLevels(levels)
        jams.keepSoon()
    }

    private fun useLevels(levels: Levels) {
        _ui.update { it.copy(levels = levels) }
        phone.post(SetWholeLevel(levels.whole))
        partMidi.whole = (levels.whole / Levels.LEVEL).let { it * it }.coerceAtMost(1f)
    }

    /** What a part sounds like. Kid Lock and the old harp play with the Rhythm part's sound too. */
    fun setPartSound(sound: PartSound, part: GroovePart = sound.part) {
        own.pick(sound, part)
        if (part == GroovePart.RHYTHM) followRhythmSound()
    }

    /** One of those he keeps. */
    fun setPartSound(kept: OwnSound, part: GroovePart) {
        own.pick(kept, part)
        if (part == GroovePart.RHYTHM) followRhythmSound()
    }

    /** Back to the sound from before, with its distortion. */
    fun takeSoundBack(part: GroovePart) {
        own.takeBack(part)
        if (part == GroovePart.RHYTHM) followRhythmSound()
    }

    /** All drums are from one kit again. */
    fun plainDrums(part: GroovePart) = own.plainDrums(part)

    /** As it was made, or as he kept it. */
    fun resetSound(part: GroovePart) {
        own.reset(part)
        if (part == GroovePart.RHYTHM) followRhythmSound()
    }

    private fun followRhythmSound() {
        val name = groove.state.value.of(GroovePart.RHYTHM).sound.name
        soundKnown = true
        // Those that are only the part's reach the engine with it.
        SoundCharacter.entries.firstOrNull { it.name == name }?.let(::useSound)
        // That was the sound as it was made.
        if (groove.state.value.of(GroovePart.RHYTHM).own != null) groove.sendSound(GroovePart.RHYTHM)
        scope.launch { settings.update { it.copy(previewSound = name) } }
    }

    fun tell(words: String?) = _ui.update { it.copy(message = words) }

    // ---- the FM-1

    fun openDevice() = open(if (_ui.value.link is LinkState.AskWhichFirmware) Sheet.FIRMWARE else Sheet.DEVICE)

    fun chooseFirmware(id: FirmwareId) {
        play.letGo()
        link.chooseFirmware(id)
        closeSheet()
    }

    /** Chooses who keeps the beat. */
    fun setFollow(on: Boolean) {
        if (on == _ui.value.follow || (on && !_ui.value.fm1Ready)) return
        if (on) {
            link.driveClock(null)
            leadsFm1 = false
            _ui.update { it.copy(follow = true, fm1Beat = null, askedBpm = null) }
        } else {
            phone.setTempo(_ui.value.tempo) // goes on at the tempo it had
            phone.post(Follow(null))
            _ui.update { it.copy(follow = false, fm1Beat = null) }
        }
    }

    /** For an FM-1 that ticks but never says where a bar begins: it begins now. */
    fun syncBarOne() { phone.post(SyncBarOne(nanos())) }

    fun hideClockTip() = _ui.update { it.copy(clockTipSeen = true) }

    private var sourceBefore: RecordSource? = null

    /** The FM-1's keys play the sound he picked, and only that is recorded. */
    fun letKeysPlaySounds(on: Boolean) {
        val ui = _ui.value
        if (on == ui.keysPlaySounds || (on && !ui.fm1Ready)) return
        _ui.update { it.copy(keysPlaySounds = on) }
        if (on) {
            sourceBefore = phone.now.tape.source
            tape.recordFrom(RecordSource.SAMPLER_ONLY)
            setMonitor(false)
            link.keyListener = object : Fm1KeyListener by keys {
                override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
                    keys.onNote(channel, note, velocity, nanos)
                    if (velocity > 0) scope.launch { tape.mark(Heard.SOUNDS) }
                }
            }
        } else {
            link.keyListener = null
            keys.onReleaseAll()
            sourceBefore?.let(tape::recordFrom)
            sourceBefore = null
        }
    }

    // ---- where the sound goes

    /** Moving the sound takes a moment, and from there on he hears everything earlier or later. In the middle of a take his notes would shift. */
    private val takesSomething: Boolean
        get() = groove.isRecording || phone.now.tape.loops.any { it.overdub } || moves.state.value.recording || sound.state.value.catching != null ||
            jams.state.value.mixing != null || performances.state.value.on && _ui.value.fm1Ready || _ui.value.lineUp?.let { it.trimMs == null && !it.failed } == true

    fun useOutput(route: OutputRoute) {
        if (route == OutputRoute.FM1_RETURN && !_ui.value.mayPlayThroughFm1) return
        moveSound(route)
    }

    private fun moveSound(route: OutputRoute) {
        waitingOutput = null
        if (route != _ui.value.output && takesSomething) {
            waitingOutput = route
            return tell("Tomo's sound moves to ${route.inWords()} as soon as this recording ends.")
        }
        if (route == OutputRoute.FM1_RETURN || route == OutputRoute.BLUETOOTH) setMonitor(false)
        audio.useOutput(route)
        if (route == OutputRoute.BLUETOOTH && !bluetoothTold) {
            bluetoothTold = true
            tell("Tomo's sound goes to Bluetooth now, which plays a little late. If your recordings play early or late, use Fix latency under Sound output.")
        }
    }

    fun setMonitor(on: Boolean) {
        if (on && !_ui.value.mayMonitor) return
        _ui.update { it.copy(monitor = on) }
        phone.post(SetMonitor(on))
    }

    /** How much later he hears the phone than Android says. */
    val lateNanos: Long get() = trimNow() * 1_000_000L

    /** [trimNow] in beats. */
    val lateBeats: Double get() = trimNow() * _ui.value.tempo / 60_000

    /** How much later he hears the phone than Android says, in ms. */
    private fun trimNow(): Int = _ui.value.run { trims[output] ?: startTrim(output) }

    private fun useDelays() {
        val ui = _ui.value
        phone.post(SetDelays(trimNow(), if (ui.profile?.id == FirmwareId.MELODEE) MELODEE_HIDDEN_MS else 0.0))
    }

    // ---- lining up recordings

    private val alongTaps = mutableListOf<Long>()
    private var clickBefore = false

    fun startLineUp() {
        tape.pause()
        clickBefore = _ui.value.metronome
        alongTaps.clear()
        _ui.update { it.copy(lineUp = LineUp()) }
        setMetronome(true)
    }

    /** He plays along with the click. [at] is when his finger came down. */
    fun tapAlongNow(at: Long) {
        val now = _ui.value.lineUp ?: return
        if (now.trimMs != null || now.failed) return
        alongTaps += at
        if (alongTaps.size < LineUp.TAPS + WARM_UP_TAPS) {
            _ui.update { it.copy(lineUp = LineUp(taps = (alongTaps.size - WARM_UP_TAPS).coerceAtLeast(0))) }
            return
        }
        val clock = phone.clock
        val trim = tapAlong(alongTaps.drop(WARM_UP_TAPS), clock.barOneNanos, clock.bpm).trimMs
        setMetronome(clickBefore)
        _ui.update { it.copy(lineUp = LineUp(LineUp.TAPS, trim, failed = trim == null)) }
        if (trim != null) setTrim(trim)
    }

    fun setTrim(ms: Int?) {
        val route = _ui.value.output
        scope.launch { settings.update { it.copy(delayTrimMs = if (ms == null) it.delayTrimMs - route else it.delayTrimMs + (route to ms)) } }
    }

    fun endLineUp() {
        val now = _ui.value.lineUp ?: return
        if (now.trimMs == null && !now.failed) setMetronome(clickBefore)
        _ui.update { it.copy(lineUp = null) }
    }

    // ---- sheets

    fun open(sheet: Sheet) = _ui.update { if (it.kidLock) it else it.copy(sheet = sheet) }

    fun closeSheet() {
        endLineUp()
        _ui.update { it.copy(sheet = null, askedBpm = null) }
        jams.quietMessage()
    }

    // ---- tempo

    /** Once for each jam: a new tempo changes how recorded loops sound, so he hears about it first. */
    private var tempoTold = false

    fun setBpm(bpm: Int) {
        val inside = bpm.coerceIn(SLOWEST_BPM, FASTEST_BPM)
        if (_ui.value.follow) return
        if (phone.now.tape.hasLoops && !tempoTold && inside != _ui.value.bpm) {
            _ui.update { it.copy(askedBpm = inside, over = Over.SONG, picksChords = false) }
            return
        }
        useBpm(inside.toDouble())
    }

    fun answerNewBpm(yes: Boolean) {
        val asked = _ui.value.askedBpm ?: return
        _ui.update { it.copy(askedBpm = null) }
        if (!yes) return
        tempoTold = true
        useBpm(asked.toDouble())
    }

    private fun useBpm(bpm: Double) {
        playedTempo(bpm)
        phone.setTempo(bpm)
    }

    /** The sound goes at this tempo already, because he played it. */
    private fun playedTempo(bpm: Double) = _ui.update { it.copy(bpm = bpm.roundToInt(), tempo = bpm) }

    private fun openedWithBpm(bpm: Double) {
        tempoTold = false
        useBpm(bpm.coerceIn(SLOWEST_BPM.toDouble(), FASTEST_BPM.toDouble()))
    }

    fun tapTempo(nanos: Long) {
        taps.tap(nanos)?.let(::setBpm)
    }

    fun setMetronome(on: Boolean) {
        _ui.update { it.copy(metronome = on) }
        phone.setMetronome(on)
        runBeatIfNeeded()
    }

    private var clickedBefore = false

    /** Something to play the first take to. Afterwards the click is as he had it. */
    private fun clickForATake(on: Boolean) {
        if (on) clickedBefore = _ui.value.metronome
        setMetronome(on || clickedBefore)
    }

    private fun runBeatIfNeeded() = phone.setRunning(beatIsOn)

    /** The phone keeps a beat for the metronome and for its own drums. The FM-1 keeps its own. */
    val beatIsOn: Boolean get() = _ui.value.metronome || (play.state.value.rhythm && !router.toFm1)

    fun startSoundAgain() = restartSound()

    /** True while something is meant to go on although nobody touches Tomo. */
    val keepsPlaying: Boolean get() = _ui.value.metronome || play.state.value.rhythm || phone.now.tape.playing || sound.state.value.catching != null

    /** What the pads that only the FM-1 has play on it. */
    private fun danceTo(gesture: PlayGesture) = when (gesture) {
        is PlayGesture.Drum -> toldFm1(GroovePart.DRUMS, low = gesture.voice == DrumVoice.KICK)
        is PlayGesture.PlayChord -> if (gesture.chord != null) toldFm1(GroovePart.RHYTHM) else Unit
        is PlayGesture.Pad -> if (gesture.velocity > 0) toldFm1(GroovePart.LEAD) else Unit
        is PlayGesture.Strum -> toldFm1(GroovePart.LEAD)
        else -> Unit
    }

    /** Tomo is going away. */
    fun allQuiet() {
        performances.stop()
        performances.stopHearing()
        sound.keep()
        sound.letGo()
        groove.rest()
        tape.pause()
        partMidiTicker?.cancel()
        partMidiTicker = null
        partMidi.silence()
        setMetronome(false)
        play.letGo()
        setMonitor(false)
        if (leadsFm1) link.driveClock(null)
        leadsFm1 = false
    }

    private var hushedClick = false

    private fun hush() {
        groove.rest()
        partMidiTicker?.cancel()
        partMidiTicker = null
        partMidi.silence()
        hushedClick = _ui.value.metronome
        play.letGo()
        tape.pause()
        if (hushedClick) setMetronome(false)
    }

    private fun unhush() {
        if (hushedClick) setMetronome(true)
        hushedClick = false
    }

    // ---- the phone's own sound

    private fun useSound(sound: SoundCharacter) {
        soundKnown = true
        _ui.update { it.copy(sound = sound) }
        phone.setSound(sound)
    }

    // ---- Kid Lock

    fun lock() {
        sound.letGo()
        groove.rest()
        play.setHold(false)
        play.setMinor(false)
        play.setSeventh(false)
        _ui.update { it.copy(kidLock = true, tomoBig = false, sheet = null, over = null, picksChords = false, askedBpm = null) }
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
        /** What Emilio's Fold measured for its speaker (docs/hardware/fold8-results.md). */
        fun startTrim(route: OutputRoute) = if (route == OutputRoute.SPEAKER) 22 else 0

        /** Where the sound goes by itself, the first one first. */
        private val FOR_EARS = listOf(OutputRoute.BLUETOOTH, OutputRoute.OTHER)

        /** Melodee's sound is this much older than Android says, from the same measurements. */
        private const val MELODEE_HIDDEN_MS = 11.6
        private const val TELL_FM1_NANOS = 300_000_000L
        private const val PART_MIDI_TICK_MS = 10L
        private const val WARM_UP_TAPS = 2
    }
}

/** For the middle of a sentence. */
fun OutputRoute.inWords(): String = when (this) {
    OutputRoute.SPEAKER -> "the phone's speaker"
    OutputRoute.FM1_RETURN -> "the FM-1"
    OutputRoute.BLUETOOTH -> "Bluetooth"
    OutputRoute.OTHER -> "what you plugged in"
}
