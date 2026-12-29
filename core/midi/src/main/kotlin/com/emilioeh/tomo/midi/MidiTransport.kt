package com.emilioeh.tomo.midi

import kotlinx.coroutines.flow.StateFlow

data class UsbMidiDevice(val productName: String)

/** Seam between `:core:midi` / `RealMidiCheck` and the Android `MidiManager` USB byte stream. */
interface MidiTransport {
    val connected: StateFlow<UsbMidiDevice?>
    fun send(message: GatedMessage, atNanos: Long = 0): Boolean // 0 = now
    var sink: MidiSink?
}
