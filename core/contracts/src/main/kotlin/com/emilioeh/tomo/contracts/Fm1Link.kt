package com.emilioeh.tomo.contracts

import kotlinx.coroutines.flow.StateFlow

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
    /** Called on the MIDI thread for notes on any channel in `profile.partChannels.values`, after echo suppression. */
    var partKeyListener: Fm1KeyListener?
        get() = null
        set(_) = Unit
    fun start()
    fun stop()
    fun chooseFirmware(id: FirmwareId)
    fun driveClock(clock: BeatClock?)        // INT: Tomo leads. null stops sending clock.
    /** Sends a Groove part Note-On (`velocity > 0`) or Note-Off (`<= 0`) scheduled at `atNanos` (`0L` = now). */
    fun playPartNote(part: GroovePart, note: Int, velocity: Int, atNanos: Long): Boolean = false
    /** Sends CC 7 (`0..127`) for a Groove part's channel through knob thinning and the outbound gate. */
    fun setPartVolume(part: GroovePart, volume: Float): Boolean = false
    /** Releases all held and look-ahead-queued notes on the active profile's Groove part channels. */
    fun silenceParts() = Unit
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
