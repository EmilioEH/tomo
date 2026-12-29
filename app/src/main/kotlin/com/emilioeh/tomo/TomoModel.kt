package com.emilioeh.tomo

import com.emilioeh.tomo.audio.SoundCharacter
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlaySurface
import com.emilioeh.tomo.contracts.PlayTarget
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.play.PlayModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What can slide in over a page. */
enum class Sheet { TEMPO, DEVICE, FIRMWARE, KEY, SOUND }

data class TomoUi(
    val link: LinkState = LinkState.Unplugged,
    val bpm: Int = 96,
    val metronome: Boolean = false,
    /** What the phone sounds like when it plays by itself. */
    val sound: SoundCharacter = SoundCharacter.SOFT_PIANO,
    val kidLock: Boolean = false,
    val sheet: Sheet? = null,
    val route: OutputRoute? = null,
    private val phoneProblem: String? = null,
    private val phoneNeedsATap: Boolean = false,
    private val chipInSettings: String = TomoSettings().flashChip,
) {
    val fm1Ready: Boolean get() = link is LinkState.Ready

    /** With an FM-1 the phone only clicks, so he can play along with music from another app. */
    private val phoneMatters get() = !fm1Ready || metronome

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

/** Everything the screens show and do. It lives as long as the app, so folding never disturbs it. Main thread only. */
class TomoModel(
    private val link: Fm1Link,
    val phone: PhoneSound,
    private val settings: SettingsStore,
    audio: StateFlow<HostStatus>,
    private val restartSound: () -> Unit,
    private val scope: CoroutineScope,
) {
    private val _ui = MutableStateFlow(TomoUi())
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

    init {
        phone.setTempo(_ui.value.bpm)
        fun follow(work: suspend () -> Unit) = scope.launch(start = CoroutineStart.UNDISPATCHED) { work() }
        follow {
            settings.settings.collect { saved ->
                _ui.update { it.copy(chipInSettings = saved.flashChip) }
                if (!soundKnown) useSound(SoundCharacter.named(saved.previewSound))
            }
        }
        follow {
            audio.collect { now ->
                _ui.update { it.copy(route = now.route, phoneProblem = now.stoppedReason ?: now.mutedReason, phoneNeedsATap = now.stoppedReason != null) }
            }
        }
        follow { link.state.collect(::onLink) }
        follow { router.follow() }
        follow { play.state.map { it.rhythm }.distinctUntilChanged().collect { runBeatIfNeeded() } }
    }

    private fun onLink(state: LinkState) = _ui.update {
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

    private fun onSwitch(ready: LinkState.Ready?) {
        play.forget()
        play.stringsAreNotes = ready != null && ready.profile.playSurface != PlaySurface.CHORDS_AND_RIBBON
    }

    // ---- the FM-1

    fun openDevice() = open(if (_ui.value.link is LinkState.AskWhichFirmware) Sheet.FIRMWARE else Sheet.DEVICE)

    fun chooseFirmware(id: FirmwareId) {
        play.letGo()
        link.chooseFirmware(id)
        closeSheet()
    }

    // ---- sheets

    fun open(sheet: Sheet) = _ui.update { if (it.kidLock) it else it.copy(sheet = sheet) }
    fun closeSheet() = _ui.update { it.copy(sheet = null) }

    // ---- tempo

    fun setBpm(bpm: Int) {
        val inside = bpm.coerceIn(SLOWEST_BPM, FASTEST_BPM)
        _ui.update { it.copy(bpm = inside) }
        phone.setTempo(inside)
    }

    fun tapTempo(nanos: Long) {
        taps.tap(nanos)?.let(::setBpm)
    }

    fun setMetronome(on: Boolean) {
        _ui.update { it.copy(metronome = on) }
        phone.setMetronome(on)
        runBeatIfNeeded()
    }

    private fun runBeatIfNeeded() = phone.setRunning(beatIsOn)

    /** The phone keeps a beat for the metronome and for its own drums. The FM-1 keeps its own. */
    val beatIsOn: Boolean get() = _ui.value.metronome || (play.state.value.rhythm && !router.toFm1)

    fun startSoundAgain() = restartSound()

    /** True while something is meant to go on although nobody touches Tomo. */
    val keepsPlaying: Boolean get() = _ui.value.metronome || play.state.value.rhythm

    fun allQuiet() {
        setMetronome(false)
        play.letGo()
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
        _ui.update { it.copy(kidLock = true, sheet = null) }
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

    private companion object {
        const val TASTE_MS = 900L
    }
}
