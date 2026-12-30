package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlaySurface
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * An FM-1 that is not there. Like the real link it does nothing before [start], plays only when Ready,
 * and turns down what the firmware cannot do.
 */
class FakeFm1Link : Fm1Link {
    data class ScheduledPartNote(val part: GroovePart, val note: Int, val velocity: Int, val atNanos: Long)

    private sealed interface Cable {
        data class Known(val profile: FirmwareProfile) : Cable
        data class Unknown(val choices: List<FirmwareId>) : Cable
    }

    private val lock = Any()
    private var started = false
    private var cable: Cable? = null

    private val _state = MutableStateFlow<LinkState>(LinkState.Unplugged)
    override val state: StateFlow<LinkState> = _state

    private val _readout = MutableStateFlow(Fm1Readout())
    override val readout: StateFlow<Fm1Readout> = _readout

    private val _externalClock = MutableStateFlow<BeatClock?>(null)
    override val externalClock: StateFlow<BeatClock?> = _externalClock

    @Volatile
    override var keyListener: Fm1KeyListener? = null

    @Volatile
    override var partKeyListener: Fm1KeyListener? = null

    private val accepted = CopyOnWriteArrayList<PlayGesture>()
    private val acceptedPartNotes = CopyOnWriteArrayList<ScheduledPartNote>()
    private val acceptedPartVolumes = CopyOnWriteArrayList<Pair<GroovePart, Float>>()
    private val silenceCount = AtomicInteger(0)

    /** Every gesture that was played, oldest first. Refused ones are left out. */
    val performed: List<PlayGesture> get() = accepted.toList()

    /** Every Groove part note accepted while Ready on a firmware with [FirmwareProfile.partChannels]. */
    val partNotes: List<ScheduledPartNote> get() = acceptedPartNotes.toList()

    /** Every Groove part CC 7 volume update accepted. */
    val partVolumes: List<Pair<GroovePart, Float>> get() = acceptedPartVolumes.toList()

    /** Number of times [silenceParts] was called while Ready on a multi-part firmware. */
    val partSilences: Int get() = silenceCount.get()

    /** The last clock Tomo asked the FM-1 to follow. */
    @Volatile
    var drivenClock: BeatClock? = null
        private set

    override fun start() = synchronized(lock) {
        started = true
        connect()
    }

    override fun stop() = synchronized(lock) {
        disconnect()
        started = false
    }

    fun plugIn(profile: FirmwareProfile) = plug(Cable.Known(profile))

    fun plugInUnknown(choices: List<FirmwareId>) = plug(Cable.Unknown(choices))

    fun unplug() = synchronized(lock) {
        disconnect()
        cable = null
    }

    override fun chooseFirmware(id: FirmwareId) = synchronized(lock) {
        if (_state.value is LinkState.AskWhichFirmware || _state.value is LinkState.Ready) {
            val profile = standInProfile(id)
            cable = Cable.Known(profile)
            _state.value = ready(profile)
        }
    }

    override fun perform(gesture: PlayGesture): Boolean {
        val profile = (_state.value as? LinkState.Ready)?.profile ?: return false
        if (!profile.canDo(gesture)) return false
        accepted += gesture
        return true
    }

    override fun playPartNote(part: GroovePart, note: Int, velocity: Int, atNanos: Long): Boolean {
        val profile = (_state.value as? LinkState.Ready)?.profile ?: return false
        if (part !in profile.partChannels || note !in 0..127) return false
        val safeVel = if (velocity > 0) velocity.coerceIn(1, 127) else 0
        acceptedPartNotes += ScheduledPartNote(part, note, safeVel, atNanos)
        return true
    }

    override fun setPartVolume(part: GroovePart, volume: Float): Boolean {
        val profile = (_state.value as? LinkState.Ready)?.profile ?: return false
        if (part !in profile.partChannels || volume.isNaN()) return false
        acceptedPartVolumes += part to volume.coerceIn(0f, 1f)
        return true
    }

    override fun silenceParts() {
        val profile = (_state.value as? LinkState.Ready)?.profile ?: return
        if (profile.partChannels.isEmpty()) return
        silenceCount.incrementAndGet()
    }

    override fun driveClock(clock: BeatClock?) {
        drivenClock = clock
    }

    /** Someone plays a key on the FM-1. Velocity 0 lets go. */
    fun pressKey(channel: Int, note: Int, velocity: Int, nanos: Long) {
        val profile = (_state.value as? LinkState.Ready)?.profile ?: return
        keyListener?.onNote(channel, note, velocity, nanos)
        if (channel in profile.partChannels.values) {
            partKeyListener?.onNote(channel, note, velocity, nanos)
        }
    }

    /** What the FM-1 shows and plays. */
    fun show(readout: Fm1Readout) {
        if (_state.value is LinkState.Ready) _readout.value = readout
    }

    /** The FM-1 sends its own clock. */
    fun sendClock(clock: BeatClock?) {
        if (_state.value is LinkState.Ready) _externalClock.value = clock
    }

    private fun plug(newCable: Cable) = synchronized(lock) {
        disconnect()
        cable = newCable
        connect()
    }

    private fun connect() {
        val cable = cable ?: return
        if (!started || _state.value != LinkState.Unplugged) return
        _state.value = LinkState.Connecting(USB_NAME)
        _state.value = when (cable) {
            is Cable.Known -> ready(cable.profile)
            is Cable.Unknown -> LinkState.AskWhichFirmware(USB_NAME, cable.choices)
        }
    }

    private fun disconnect() {
        if (_state.value == LinkState.Unplugged) return
        _state.value = LinkState.Unplugged
        _readout.value = Fm1Readout()
        _externalClock.value = null
        keyListener?.onReleaseAll()
        partKeyListener?.onReleaseAll()
    }

    private fun ready(profile: FirmwareProfile) =
        LinkState.Ready(profile, version = null, chip = "UC25HQ80", chipSource = ChipSource.SET_BY_YOU)

    private fun FirmwareProfile.canDo(gesture: PlayGesture): Boolean = when (gesture) {
        is PlayGesture.Strum -> playSurface == PlaySurface.CHORDS_AND_RIBBON
        is PlayGesture.Throw, is PlayGesture.Scene -> playSurface == PlaySurface.THROWS_AND_SCENES
        is PlayGesture.Rhythm -> id == FirmwareId.FOMNI
        is PlayGesture.Knob -> knobs.any { it.id == gesture.knobId && it.live }
        is PlayGesture.KeyLight -> hasKeyLights
        is PlayGesture.Pad -> id != FirmwareId.FOMNI
        is PlayGesture.Drum -> id != FirmwareId.FOMNI && id != FirmwareId.LOOM8
        is PlayGesture.PlayChord, PlayGesture.LetGoOfEverything -> true
    }

    private companion object {
        const val USB_NAME = "Stand-in FM-1"
    }
}
